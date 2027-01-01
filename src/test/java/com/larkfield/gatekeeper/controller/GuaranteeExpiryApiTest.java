package com.larkfield.gatekeeper.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

// Marketing guarantee and AI 7-day expiry coverage, including fixed-rule denials.
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:file:gatekeeper-guarantee?mode=memory&cache=shared"
})
@AutoConfigureMockMvc
class GuaranteeExpiryApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void allowsFirstMarketingSendUnderCap() throws Exception {
        insertActiveMember("M93001");
        postSend("REQ93001", "M93001", "campaigns", "in_app", "marketing",
                "2026-11-16T12:00:00Z", "2026-11-16T12:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));
    }

    @Test
    void guaranteesMarketingWhenWeeklyCampaignCapWouldDeny() throws Exception {
        insertActiveMember("M93002");
        allowEngagement("REQ93002A", "M93002", "2026-11-16T12:00:00Z");
        allowEngagement("REQ93002B", "M93002", "2026-11-17T13:00:00Z");
        allowEngagement("REQ93002C", "M93002", "2026-11-18T14:00:00Z");
        // No marketing ALLOW in the rolling 7d, so the weekly campaign cap cannot drop this send.
        postSend("REQ93002D", "M93002", "campaigns", "in_app", "marketing",
                "2026-11-19T15:00:00Z", "2026-11-19T15:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("marketing_guarantee"));
        assertStored("REQ93002D", "ALLOW", "marketing_guarantee");
    }

    @Test
    void guaranteesMarketingWhenDailyCampaignCapWouldDefer() throws Exception {
        insertActiveMember("M93003");
        allowEngagement("REQ93003A", "M93003", "2026-11-16T12:00:00Z");
        postSend("REQ93003B", "M93003", "campaigns", "in_app", "marketing",
                "2026-11-16T18:00:00Z", "2026-11-16T18:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("marketing_guarantee"));
        assertStored("REQ93003B", "ALLOW", "marketing_guarantee");
    }

    @Test
    void secondMarketingWithin7dDefersOnDailyCap() throws Exception {
        insertActiveMember("M93004");
        postSend("REQ93004A", "M93004", "campaigns", "in_app", "marketing",
                "2026-11-16T12:00:00Z", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        postSend("REQ93004B", "M93004", "campaigns", "in_app", "marketing",
                "2026-11-16T18:00:00Z", "2026-11-16T18:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DEFER"))
                .andExpect(jsonPath("$.data.reason").value("daily_cap"));
        assertStored("REQ93004B", "DEFER", "daily_cap");
    }

    @Test
    void secondMarketingWithin7dDeniesOnWeeklyCap() throws Exception {
        insertActiveMember("M93005");
        postSend("REQ93005A", "M93005", "campaigns", "in_app", "marketing",
                "2026-11-16T12:00:00Z", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        allowEngagement("REQ93005B", "M93005", "2026-11-17T13:00:00Z");
        allowEngagement("REQ93005C", "M93005", "2026-11-18T14:00:00Z");
        postSend("REQ93005D", "M93005", "campaigns", "in_app", "marketing",
                "2026-11-19T15:00:00Z", "2026-11-19T15:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("weekly_cap"));
        assertStored("REQ93005D", "DENY", "weekly_cap");
    }

    @Test
    void engagementSendsDoNotConsumeMarketingGuarantee() throws Exception {
        insertActiveMember("M93006");
        allowEngagement("REQ93006A", "M93006", "2026-11-16T12:00:00Z");
        allowEngagement("REQ93006B", "M93006", "2026-11-17T13:00:00Z");
        allowEngagement("REQ93006C", "M93006", "2026-11-18T14:00:00Z");
        postSend("REQ93006D", "M93006", "campaigns", "in_app", "marketing",
                "2026-11-19T15:00:00Z", "2026-11-19T15:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("marketing_guarantee"));
    }

    @Test
    void deniedMarketingDoesNotConsumeGuarantee() throws Exception {
        insertActiveMember("M93007");
        allowEngagement("REQ93007A", "M93007", "2026-11-16T12:00:00Z");
        allowEngagement("REQ93007B", "M93007", "2026-11-17T13:00:00Z");
        allowEngagement("REQ93007C", "M93007", "2026-11-18T14:00:00Z");
        postSend("REQ93007D", "M93007", "campaigns", "sms", "marketing",
                "2026-11-19T10:00:00Z", "2026-11-19T10:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("no_opt_in"));
        postSend("REQ93007E", "M93007", "campaigns", "in_app", "marketing",
                "2026-11-19T15:00:00Z", "2026-11-19T15:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("marketing_guarantee"));
    }

    @Test
    void marketingGuaranteeDoesNotBypassOptOut() throws Exception {
        insertActiveMember("M93008");
        insertConsent("M93008", "email", "opt_out", "2026-11-10T00:00:00Z");
        allowEngagement("REQ93008A", "M93008", "2026-11-16T12:00:00Z");
        allowEngagement("REQ93008B", "M93008", "2026-11-17T13:00:00Z");
        allowEngagement("REQ93008C", "M93008", "2026-11-18T14:00:00Z");
        postSend("REQ93008D", "M93008", "campaigns", "email", "marketing",
                "2026-11-19T15:00:00Z", "2026-11-19T15:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("opted_out"));
    }

    @Test
    void marketingGuaranteeDoesNotBypassTerminatedStatus() throws Exception {
        insertMember("M93009", "terminated", "2026-11-10T00:00:00Z");
        postSend("REQ93009", "M93009", "campaigns", "in_app", "marketing",
                "2026-11-16T12:00:00Z", "2026-11-16T12:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("terminated"));
    }

    @Test
    void marketingSendDuringEngagementPauseStillAllows() throws Exception {
        insertActiveMember("M93010");
        // Engagement pause is 2026-11-21 13:48Z to 16:31Z; marketing is outside that scope.
        postSend("REQ93010", "M93010", "campaigns", "in_app", "marketing",
                "2026-11-21T14:00:00Z", "2026-11-21T14:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));
    }

    @Test
    void marketingGuaranteeRenewsAfterSevenDays() throws Exception {
        insertActiveMember("M93011");
        postSend("REQ93011A", "M93011", "campaigns", "in_app", "marketing",
                "2026-11-16T12:00:00Z", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        allowEngagement("REQ93011B", "M93011", "2026-11-17T13:00:00Z");
        allowEngagement("REQ93011C", "M93011", "2026-11-18T14:00:00Z");
        // Nov 16 marketing leaves the 7d window at Nov 23 12:00Z, so this engagement send can ALLOW.
        allowEngagement("REQ93011D", "M93011", "2026-11-23T12:00:00Z");
        postSend("REQ93011E", "M93011", "campaigns", "in_app", "marketing",
                "2026-11-23T13:00:00Z", "2026-11-23T13:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("marketing_guarantee"));
    }

    @Test
    void deniesAiSendSevenDaysAfterRequestedAt() throws Exception {
        insertActiveMember("M93012");
        postSend("REQ93012", "M93012", "ai_assistant", "in_app", "engagement",
                "2026-11-16T12:00:00Z", "2026-11-23T12:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("expired"))
                .andExpect(jsonPath("$.data.retry_after").value((Object) null));
        assertStored("REQ93012", "DENY", "expired");
    }

    @Test
    void allowsAiSendJustUnderSevenDays() throws Exception {
        insertActiveMember("M93013");
        postSend("REQ93013", "M93013", "ai_assistant", "in_app", "engagement",
                "2026-11-16T12:00:00Z", "2026-11-23T11:59:59Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));
    }

    @Test
    void expiredAiDoesNotDeferOnDailyCap() throws Exception {
        insertActiveMember("M93014");
        postSend("REQ93014A", "M93014", "ai_assistant", "in_app", "engagement",
                "2026-11-23T10:00:00Z", "2026-11-23T10:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        postSend("REQ93014B", "M93014", "ai_assistant", "in_app", "engagement",
                "2026-11-16T12:00:00Z", "2026-11-23T12:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("expired"));
    }

    @Test
    void unexpiredAiStillDefersOnDailyCap() throws Exception {
        insertActiveMember("M93015");
        postSend("REQ93015A", "M93015", "ai_assistant", "in_app", "engagement",
                "2026-11-16T12:00:00Z", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        postSend("REQ93015B", "M93015", "ai_assistant", "in_app", "engagement",
                "2026-11-16T13:00:00Z", "2026-11-16T18:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DEFER"))
                .andExpect(jsonPath("$.data.reason").value("daily_cap"));
    }

    @Test
    void campaignSendSevenDaysAfterRequestedAtStillAllows() throws Exception {
        insertActiveMember("M93016");
        postSend("REQ93016", "M93016", "campaigns", "in_app", "engagement",
                "2026-11-16T12:00:00Z", "2026-11-23T12:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));
    }

    @Test
    void expiredAiStillHonorsOptOut() throws Exception {
        insertActiveMember("M93017");
        insertConsent("M93017", "email", "opt_out", "2026-11-10T00:00:00Z");
        postSend("REQ93017", "M93017", "ai_assistant", "email", "engagement",
                "2026-11-16T12:00:00Z", "2026-11-23T12:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("opted_out"));
    }

    @Test
    void duplicateExpiredAiReturnsStoredDecision() throws Exception {
        insertActiveMember("M93018");
        postSend("REQ93018", "M93018", "ai_assistant", "in_app", "engagement",
                "2026-11-16T12:00:00Z", "2026-11-23T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("expired"));
        postSend("REQ93018", "M93018", "ai_assistant", "in_app", "engagement",
                "2026-11-16T12:00:00Z", "2026-11-23T12:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("expired"));
        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ?", Integer.class, "REQ93018");
        assertEquals(1, stored);
    }

    private void allowEngagement(String requestId, String memberId, String sendAt) throws Exception {
        postSend(requestId, memberId, "campaigns", "in_app", "engagement", sendAt, sendAt)
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
    }

    private org.springframework.test.web.servlet.ResultActions postSend(
            String requestId,
            String memberId,
            String source,
            String channel,
            String category,
            String requestedAt,
            String sendAt) throws Exception {
        return mockMvc.perform(post("/v1/decisions")
                .contentType(APPLICATION_JSON)
                .content(requestJson(requestId, memberId, source, channel, category, requestedAt, sendAt)));
    }

    private static String requestJson(
            String requestId,
            String memberId,
            String source,
            String channel,
            String category,
            String requestedAt,
            String sendAt) {
        return """
                {
                  "request_id": "%s",
                  "member_id": "%s",
                  "source_system": "%s",
                  "channel": "%s",
                  "category": "%s",
                  "requested_at": "%s",
                  "send_at": "%s",
                  "template_id": "guarantee_check"
                }
                """.formatted(requestId, memberId, source, channel, category, requestedAt, sendAt);
    }

    private void insertActiveMember(String memberId) {
        insertMember(memberId, "active", null);
    }

    private void insertMember(String memberId, String status, String statusChangedAt) {
        jdbcTemplate.update(
                """
                insert into members (
                    member_id, client_id, program, enrolled_at, status, status_changed_at, timezone, device_os
                ) values (?, 'C01', 'WEIGHT', '2026-11-01T00:00:00Z', ?, ?, 'America/New_York', 'ios')
                """,
                memberId,
                status,
                statusChangedAt);
    }

    private void insertConsent(String memberId, String channel, String event, String occurredAt) {
        jdbcTemplate.update(
                """
                insert into consent_events (member_id, channel, event, occurred_at, source)
                values (?, ?, ?, ?, 'test')
                """,
                memberId,
                channel,
                event,
                occurredAt);
    }

    private void assertStored(String requestId, String outcome, String reason) {
        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                requestId,
                outcome,
                reason);
        assertEquals(1, stored);
    }
}
