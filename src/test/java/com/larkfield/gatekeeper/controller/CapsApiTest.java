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

// Caps coverage: rolling 24h/7d budgets, independent sources, and uncapped categories.
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:file:gatekeeper-caps?mode=memory&cache=shared"
})
@AutoConfigureMockMvc
class CapsApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void allowsFirstCampaignSendUnderDailyCap() throws Exception {
        insertActiveMember("M91001");
        postInApp("REQ91001", "M91001", "campaigns", "engagement", "2026-11-16T12:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));
    }

    @Test
    void defersSecondCampaignSendWithin24h() throws Exception {
        insertActiveMember("M91002");
        postInApp("REQ91002A", "M91002", "campaigns", "engagement", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        // Campaigns allow 1 send per rolling 24h; the second is delayed, not dropped.
        postInApp("REQ91002B", "M91002", "campaigns", "engagement", "2026-11-16T18:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DEFER"))
                .andExpect(jsonPath("$.data.reason").value("daily_cap"));
        assertStored("REQ91002B", "DEFER", "daily_cap");
    }

    @Test
    void deniesFourthCampaignSendWithin7d() throws Exception {
        insertActiveMember("M91003");
        postInApp("REQ91003A", "M91003", "campaigns", "engagement", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        postInApp("REQ91003B", "M91003", "campaigns", "engagement", "2026-11-17T13:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        postInApp("REQ91003C", "M91003", "campaigns", "engagement", "2026-11-18T14:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        // Campaigns allow 3 sends per rolling 7d; the fourth is denied.
        postInApp("REQ91003D", "M91003", "campaigns", "engagement", "2026-11-19T15:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("weekly_cap"));
        assertStored("REQ91003D", "DENY", "weekly_cap");
    }

    @Test
    void allowsAiSendAfterCampaignDailyCap() throws Exception {
        insertActiveMember("M91004");
        postInApp("REQ91004A", "M91004", "campaigns", "engagement", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        postInApp("REQ91004B", "M91004", "campaigns", "engagement", "2026-11-16T18:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("DEFER"));
        // AI has its own budget; a campaign cap does not consume it.
        postInApp("REQ91004C", "M91004", "ai_assistant", "engagement", "2026-11-16T19:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));
    }

    @Test
    void defersSecondAiSendWithin24h() throws Exception {
        insertActiveMember("M91005");
        postInApp("REQ91005A", "M91005", "ai_assistant", "engagement", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        postInApp("REQ91005B", "M91005", "ai_assistant", "engagement", "2026-11-16T18:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DEFER"))
                .andExpect(jsonPath("$.data.reason").value("daily_cap"));
        assertStored("REQ91005B", "DEFER", "daily_cap");
    }

    @Test
    void deniesFourthAiSendWithin7d() throws Exception {
        insertActiveMember("M91006");
        postInApp("REQ91006A", "M91006", "ai_assistant", "engagement", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        postInApp("REQ91006B", "M91006", "ai_assistant", "engagement", "2026-11-17T13:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        postInApp("REQ91006C", "M91006", "ai_assistant", "engagement", "2026-11-18T14:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        postInApp("REQ91006D", "M91006", "ai_assistant", "engagement", "2026-11-19T15:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("weekly_cap"));
        assertStored("REQ91006D", "DENY", "weekly_cap");
    }

    @Test
    void allowsSecondCoachSendWithin24h() throws Exception {
        insertActiveMember("M91007");
        postInApp("REQ91007A", "M91007", "coach", "engagement", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        // Coach allows 2 sends per rolling 24h.
        postInApp("REQ91007B", "M91007", "coach", "engagement", "2026-11-16T18:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));
    }

    @Test
    void defersThirdCoachSendWithin24h() throws Exception {
        insertActiveMember("M91008");
        postInApp("REQ91008A", "M91008", "coach", "engagement", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        postInApp("REQ91008B", "M91008", "coach", "engagement", "2026-11-16T15:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        postInApp("REQ91008C", "M91008", "coach", "engagement", "2026-11-16T18:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DEFER"))
                .andExpect(jsonPath("$.data.reason").value("daily_cap"));
        assertStored("REQ91008C", "DEFER", "daily_cap");
    }

    @Test
    void deniesSixthCoachSendWithin7d() throws Exception {
        insertActiveMember("M91009");
        postInApp("REQ91009A", "M91009", "coach", "engagement", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        postInApp("REQ91009B", "M91009", "coach", "engagement", "2026-11-17T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        postInApp("REQ91009C", "M91009", "coach", "engagement", "2026-11-18T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        postInApp("REQ91009D", "M91009", "coach", "engagement", "2026-11-19T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        postInApp("REQ91009E", "M91009", "coach", "engagement", "2026-11-20T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        // Coach allows 5 sends per rolling 7d; the sixth is denied.
        postInApp("REQ91009F", "M91009", "coach", "engagement", "2026-11-21T12:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("weekly_cap"));
        assertStored("REQ91009F", "DENY", "weekly_cap");
    }

    @Test
    void allowsRepeatedClinicalSendsWithin24h() throws Exception {
        insertActiveMember("M91010");
        postInApp("REQ91010A", "M91010", "clinical_ops", "clinical", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        postInApp("REQ91010B", "M91010", "clinical_ops", "clinical", "2026-11-16T15:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        postInApp("REQ91010C", "M91010", "clinical_ops", "clinical", "2026-11-16T18:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));
    }

    @Test
    void allowsRepeatedTransactionalSendsWithin24h() throws Exception {
        insertActiveMember("M91011");
        postInApp("REQ91011A", "M91011", "transactional", "transactional", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        postInApp("REQ91011B", "M91011", "transactional", "transactional", "2026-11-16T18:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));
    }

    @Test
    void doesNotCountDeniedSendTowardCampaignCap() throws Exception {
        insertActiveMember("M91012");
        // SMS with no opt-in is denied and must not consume the campaign budget.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content(requestJson(
                                "REQ91012A", "M91012", "campaigns", "sms", "engagement", "2026-11-16T12:00:00Z")))
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("no_opt_in"));
        postInApp("REQ91012B", "M91012", "campaigns", "engagement", "2026-11-16T18:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));
    }

    private org.springframework.test.web.servlet.ResultActions postInApp(
            String requestId, String memberId, String source, String category, String sendAt) throws Exception {
        return mockMvc.perform(post("/v1/decisions")
                .contentType(APPLICATION_JSON)
                .content(requestJson(requestId, memberId, source, "in_app", category, sendAt)));
    }

    private static String requestJson(
            String requestId, String memberId, String source, String channel, String category, String sendAt) {
        return """
                {
                  "request_id": "%s",
                  "member_id": "%s",
                  "source_system": "%s",
                  "channel": "%s",
                  "category": "%s",
                  "requested_at": "%s",
                  "send_at": "%s",
                  "template_id": "cap_check"
                }
                """.formatted(requestId, memberId, source, channel, category, sendAt, sendAt);
    }

    private void insertActiveMember(String memberId) {
        jdbcTemplate.update(
                """
                insert into members (
                    member_id, client_id, program, enrolled_at, status, status_changed_at, timezone, device_os
                ) values (?, 'C01', 'WEIGHT', '2026-11-01T00:00:00Z', 'active', null, 'America/New_York', 'ios')
                """,
                memberId);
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
