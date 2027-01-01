package com.larkfield.gatekeeper.controller;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

// Ops coverage: outcome counts, recent decisions, AI/SMS breakdown, kill switch, and the Ops page.
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:file:gatekeeper-ops?mode=memory&cache=shared"
})
@AutoConfigureMockMvc
class OpsApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void opsSummaryCountsAllowDenyAndDefer() throws Exception {
        JsonNode before = opsSummary();
        insertActiveMember("M96001");
        decide("REQ96001A", "M96001", "campaigns", "in_app", "engagement", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        decide("REQ96001B", "M96001", "campaigns", "in_app", "engagement", "2026-11-16T18:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("DEFER"));
        insertMember("M96001D", "terminated", "2026-11-16T14:00:00Z");
        decide("REQ96001C", "M96001D", "campaigns", "in_app", "engagement", "2026-11-18T13:01:00Z")
                .andExpect(jsonPath("$.data.outcome").value("DENY"));
        JsonNode after = opsSummary();
        assertEquals(before.path("outcomes").path("ALLOW").asInt() + 1, after.path("outcomes").path("ALLOW").asInt());
        assertEquals(before.path("outcomes").path("DENY").asInt() + 1, after.path("outcomes").path("DENY").asInt());
        assertEquals(before.path("outcomes").path("DEFER").asInt() + 1, after.path("outcomes").path("DEFER").asInt());
    }

    @Test
    void opsSummaryListsRecentDecisionsNewestFirst() throws Exception {
        insertActiveMember("M96002");
        decide("REQ96002A", "M96002", "transactional", "in_app", "transactional", "2026-12-02T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        decide("REQ96002B", "M96002", "transactional", "in_app", "transactional", "2026-12-02T13:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        JsonNode recent = opsSummary().path("recent_decisions");
        assertTrue(indexOf(recent, "REQ96002B") < indexOf(recent, "REQ96002A"));
    }

    @Test
    void opsRecentDecisionsDefaultToTwentyPerPage() throws Exception {
        insertActiveMember("M96009");
        insertRecentDecisions("M96009", 21, "2026-12-03");
        JsonNode data = opsSummary();
        assertEquals(20, data.path("recent_decisions").size());
        assertEquals(1, data.path("recent_page").path("page").asInt());
        assertEquals(20, data.path("recent_page").path("page_size").asInt());
        assertTrue(data.path("recent_page").path("total").asInt() >= 21);
    }

    @Test
    void opsRecentDecisionsSecondPageReturnsNextBatch() throws Exception {
        insertActiveMember("M96010");
        insertRecentDecisions("M96010", 21, "2026-12-04");
        JsonNode first = opsSummary(1).path("recent_decisions");
        JsonNode second = opsSummary(2).path("recent_decisions");
        assertEquals(20, first.size());
        assertTrue(second.size() >= 1);
        assertTrue(second.size() <= 20);
        assertEquals(Integer.MAX_VALUE, indexOf(second, first.get(0).path("request_id").asText()));
        assertEquals("REQ96010-21", first.get(0).path("request_id").asText());
    }

    @Test
    void opsPageOffersRecentDecisionPaging() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Previous")))
                .andExpect(content().string(containsString("Next")));
    }

    @Test
    void opsSummaryBreaksDownAiVolumeAndReasons() throws Exception {
        JsonNode before = opsSummary().path("ai");
        insertActiveMember("M96003");
        decide("REQ96003A", "M96003", "ai_assistant", "in_app", "engagement", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        decide("REQ96003B", "M96003", "ai_assistant", "in_app", "engagement", "2026-11-16T18:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("DEFER"));
        JsonNode after = opsSummary().path("ai");
        assertEquals(before.path("volume").asInt() + 1, after.path("volume").asInt());
        assertEquals(before.path("reasons").path("allowed").asInt() + 1, after.path("reasons").path("allowed").asInt());
        assertEquals(before.path("reasons").path("daily_cap").asInt() + 1, after.path("reasons").path("daily_cap").asInt());
    }

    @Test
    void opsSummaryBreaksDownSmsVolumeAndReasons() throws Exception {
        JsonNode before = opsSummary().path("sms");
        insertActiveMember("M96004");
        insertConsent("M96004", "sms", "opt_in", "2026-11-01T00:00:00Z");
        decide("REQ96004A", "M96004", "campaigns", "sms", "engagement", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        decide("REQ96004B", "M96004", "campaigns", "sms", "engagement", "2026-11-16T18:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("DEFER"));
        JsonNode after = opsSummary().path("sms");
        assertEquals(before.path("volume").asInt() + 1, after.path("volume").asInt());
        assertEquals(before.path("reasons").path("allowed").asInt() + 1, after.path("reasons").path("allowed").asInt());
        assertEquals(before.path("reasons").path("daily_cap").asInt() + 1, after.path("reasons").path("daily_cap").asInt());
    }

    @Test
    void opsSummaryShowsKillSwitchResumedAfterLoadedHistory() throws Exception {
        mockMvc.perform(get("/v1/ops"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.kill_switch.paused").value(false));
    }

    @Test
    void opsPauseStopsSubsequentSends() throws Exception {
        insertActiveMember("M96005");
        pause("2026-11-30T12:00:00Z", "Stop all sending");
        mockMvc.perform(get("/v1/ops"))
                .andExpect(jsonPath("$.data.kill_switch.paused").value(true));
        decide("REQ96005", "M96005", "campaigns", "in_app", "engagement", "2026-11-30T13:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("paused"));
        resume("2026-11-30T14:00:00Z");
    }

    @Test
    void opsPauseStopsClinicalSends() throws Exception {
        insertActiveMember("M96006");
        pause("2026-11-30T12:00:00Z", "Stop all sending");
        decide("REQ96006", "M96006", "clinical_ops", "in_app", "clinical", "2026-11-30T13:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("paused"));
        resume("2026-11-30T14:00:00Z");
    }

    @Test
    void opsResumeAllowsSubsequentSends() throws Exception {
        insertActiveMember("M96007");
        pause("2026-11-30T12:00:00Z", "Stop all sending");
        resume("2026-11-30T14:00:00Z");
        mockMvc.perform(get("/v1/ops"))
                .andExpect(jsonPath("$.data.kill_switch.paused").value(false));
        decide("REQ96007", "M96007", "campaigns", "in_app", "engagement", "2026-11-30T15:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));
    }

    @Test
    void opsPauseDoesNotRewriteStoredAllow() throws Exception {
        insertActiveMember("M96008");
        decide("REQ96008", "M96008", "transactional", "in_app", "transactional", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        pause("2026-11-30T12:00:00Z", "Stop all sending");
        mockMvc.perform(get("/v1/decisions/REQ96008"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        resume("2026-11-30T14:00:00Z");
    }

    @Test
    void opsPageIsServed() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(containsString("kill switch")))
                .andExpect(content().string(containsString("recent decisions")));
    }

    private JsonNode opsSummary() throws Exception {
        return opsSummary(1);
    }

    private JsonNode opsSummary(int page) throws Exception {
        MvcResult result = mockMvc.perform(get("/v1/ops").param("page", String.valueOf(page)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("data");
    }

    private void insertRecentDecisions(String memberId, int count, String day) throws Exception {
        for (int i = 1; i <= count; i++) {
            String sendAt = "%sT%02d:00:00Z".formatted(day, i);
            decide("REQ%s-%02d".formatted(memberId.substring(1), i), memberId, "transactional", "in_app", "transactional", sendAt)
                    .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        }
    }

    private static int indexOf(JsonNode recent, String requestId) {
        for (int i = 0; i < recent.size(); i++) {
            if (requestId.equals(recent.get(i).path("request_id").asText())) {
                return i;
            }
        }
        return Integer.MAX_VALUE;
    }

    private org.springframework.test.web.servlet.ResultActions decide(
            String requestId,
            String memberId,
            String source,
            String channel,
            String category,
            String sendAt) throws Exception {
        return mockMvc.perform(post("/v1/decisions")
                .contentType(APPLICATION_JSON)
                .content(requestJson(requestId, memberId, source, channel, category, sendAt)));
    }

    private void pause(String occurredAt, String note) throws Exception {
        mockMvc.perform(post("/v1/ops/control")
                        .contentType(APPLICATION_JSON)
                        .content(controlJson("pause", occurredAt, note)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    private void resume(String occurredAt) throws Exception {
        mockMvc.perform(post("/v1/ops/control")
                        .contentType(APPLICATION_JSON)
                        .content(controlJson("resume", occurredAt, "Resume sending")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    private static String requestJson(
            String requestId,
            String memberId,
            String source,
            String channel,
            String category,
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
                  "template_id": "ops_check"
                }
                """.formatted(requestId, memberId, source, channel, category, sendAt, sendAt);
    }

    private static String controlJson(String action, String occurredAt, String note) {
        return """
                {"action":"%s","actor":"ops","note":"%s","occurred_at":"%s"}
                """.formatted(action, note, occurredAt);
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
}
