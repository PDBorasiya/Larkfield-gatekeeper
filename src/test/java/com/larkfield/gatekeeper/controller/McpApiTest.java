package com.larkfield.gatekeeper.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

// MCP check tools: same policy as decide, read-only, and a recorded-decision lookup.
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.datasource.url=jdbc:sqlite:file:gatekeeper-mcp?mode=memory&cache=shared"
        })
@AutoConfigureMockMvc
class McpApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void checkAllowsValidRequestWithoutRecording() throws Exception {
        insertActiveMember("M95001");
        check("REQ95001", "M95001", "campaigns", "in_app", "engagement", "2026-11-16T12:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));
        assertEquals(0, countByRequestId("REQ95001"));
    }

    @Test
    void checkDeniesTerminatedMemberWithoutRecording() throws Exception {
        insertMember("M95002", "terminated", "2026-11-16T14:00:00Z");
        check("REQ95002", "M95002", "campaigns", "in_app", "engagement", "2026-11-18T13:01:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("terminated"));
        assertEquals(0, countByRequestId("REQ95002"));
    }

    @Test
    void checkDeniesOptedOutChannelWithoutRecording() throws Exception {
        insertActiveMember("M95003");
        insertConsent("M95003", "email", "opt_out", "2026-10-21T22:54:00Z");
        check("REQ95003", "M95003", "campaigns", "email", "engagement", "2026-11-16T13:10:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("opted_out"));
        assertEquals(0, countByRequestId("REQ95003"));
    }

    @Test
    void checkDeniesPausedEngagementWithoutRecording() throws Exception {
        insertActiveMember("M95004");
        check("REQ95004", "M95004", "campaigns", "in_app", "engagement", "2026-11-21T15:55:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("paused"));
        assertEquals(0, countByRequestId("REQ95004"));
    }

    @Test
    void checkDefersDailyCapWithoutRecording() throws Exception {
        insertActiveMember("M95005");
        decide("REQ95005A", "M95005", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        check("REQ95005B", "M95005", "campaigns", "in_app", "engagement", "2026-11-16T18:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DEFER"))
                .andExpect(jsonPath("$.data.reason").value("daily_cap"))
                .andExpect(jsonPath("$.data.retry_after").isNotEmpty());
        assertEquals(0, countByRequestId("REQ95005B"));
    }

    @Test
    void checkDoesNotBurnDailyCap() throws Exception {
        insertActiveMember("M95006");
        // A preview ALLOW must not consume the campaign budget for the later recorded send.
        check("REQ95006A", "M95006", "campaigns", "in_app", "engagement", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        decide("REQ95006B", "M95006", "2026-11-16T12:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));
        assertEquals(0, countByRequestId("REQ95006A"));
        assertStored("REQ95006B", "ALLOW", "allowed");
    }

    @Test
    void checkReturnsStoredDecisionWithoutRewriting() throws Exception {
        insertActiveMember("M95007");
        decide("REQ95007", "M95007", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        check("REQ95007", "M95007", "campaigns", "in_app", "engagement", "2026-11-16T12:00:00Z")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.decided_at").value("2026-11-16T12:00:00Z"));
        assertStored("REQ95007", "ALLOW", "allowed");
        assertEquals(1, countByRequestId("REQ95007"));
    }

    @Test
    void getDecisionReturnsRecordedOutcomeAndReason() throws Exception {
        insertActiveMember("M95008");
        decide("REQ95008", "M95008", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        mockMvc.perform(get("/v1/decisions/REQ95008"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.request_id").value("REQ95008"))
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));
    }

    @Test
    void getDecisionMissingRequestReturnsNotFoundWithoutWriting() throws Exception {
        mockMvc.perform(get("/v1/decisions/REQ95009"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("not_found"));
        assertEquals(0, countByRequestId("REQ95009"));
    }

    @Test
    void checkMalformedJsonReturnsErrorEnvelope() throws Exception {
        mockMvc.perform(post("/v1/checks")
                        .contentType(APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("invalid_request"));
    }

    @Test
    void mcpListsOnlyCheckOutreachAndGetDecision() throws Exception {
        JsonNode result = mcp("tools/list", "{}");
        List<String> names = new ArrayList<>();
        result.get("tools").forEach(tool -> names.add(tool.get("name").asText()));
        assertEquals(List.of("check_outreach", "get_decision"), names.stream().sorted().toList());
    }

    @Test
    void mcpCheckOutreachAllowsWithoutRecording() throws Exception {
        insertActiveMember("M95010");
        JsonNode data = mcpToolData("check_outreach", requestJson(
                "REQ95010", "M95010", "campaigns", "in_app", "engagement", "2026-11-16T12:00:00Z"));
        assertEquals("ALLOW", data.get("outcome").asText());
        assertEquals("allowed", data.get("reason").asText());
        assertEquals(0, countByRequestId("REQ95010"));
    }

    @Test
    void mcpCheckOutreachDoesNotBurnDailyCap() throws Exception {
        insertActiveMember("M95011");
        JsonNode preview = mcpToolData("check_outreach", requestJson(
                "REQ95011A", "M95011", "campaigns", "in_app", "engagement", "2026-11-16T12:00:00Z"));
        assertEquals("ALLOW", preview.get("outcome").asText());
        decide("REQ95011B", "M95011", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        assertEquals(0, countByRequestId("REQ95011A"));
    }

    @Test
    void mcpGetDecisionReturnsRecordedOutcome() throws Exception {
        insertActiveMember("M95012");
        decide("REQ95012", "M95012", "2026-11-16T12:00:00Z")
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
        JsonNode data = mcpToolData("get_decision", "{\"request_id\":\"REQ95012\"}");
        assertEquals("ALLOW", data.get("outcome").asText());
        assertEquals("allowed", data.get("reason").asText());
    }

    @Test
    void mcpGetDecisionUnknownRequestDoesNotWrite() throws Exception {
        JsonNode payload = mcpToolPayload("get_decision", "{\"request_id\":\"REQ95013\"}");
        assertTrue(payload.path("success").asBoolean() == false
                || payload.path("error").path("code").asText().equals("not_found")
                || payload.path("isError").asBoolean());
        assertEquals(0, countByRequestId("REQ95013"));
    }

    private org.springframework.test.web.servlet.ResultActions check(
            String requestId,
            String memberId,
            String source,
            String channel,
            String category,
            String sendAt) throws Exception {
        return mockMvc.perform(post("/v1/checks")
                .contentType(APPLICATION_JSON)
                .content(requestJson(requestId, memberId, source, channel, category, sendAt)));
    }

    private org.springframework.test.web.servlet.ResultActions decide(
            String requestId, String memberId, String sendAt) throws Exception {
        return mockMvc.perform(post("/v1/decisions")
                .contentType(APPLICATION_JSON)
                .content(requestJson(requestId, memberId, "campaigns", "in_app", "engagement", sendAt)));
    }

    private JsonNode mcpToolData(String name, String argumentsJson) throws Exception {
        JsonNode payload = mcpToolPayload(name, argumentsJson);
        return payload.has("data") ? payload.get("data") : payload;
    }

    private JsonNode mcpToolPayload(String name, String argumentsJson) throws Exception {
        JsonNode result = mcp("tools/call",
                "{\"name\":\"" + name + "\",\"arguments\":" + argumentsJson + "}");
        String text = result.get("content").get(0).get("text").asText();
        return objectMapper.readTree(text);
    }

    private JsonNode mcp(String method, String paramsJson) throws Exception {
        MvcResult result = mockMvc.perform(post("/mcp")
                        .contentType(APPLICATION_JSON)
                        .accept(APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                        .header("MCP-Protocol-Version", "2025-03-26")
                        .content("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"" + method
                                + "\",\"params\":" + paramsJson + "}"))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        if (body.startsWith("data:")) {
            body = body.substring(body.indexOf('{'));
        }
        JsonNode root = objectMapper.readTree(body);
        return root.get("result");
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
                  "template_id": "mcp_check"
                }
                """.formatted(requestId, memberId, source, channel, category, sendAt, sendAt);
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

    private int countByRequestId(String requestId) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ?", Integer.class, requestId);
        return count == null ? 0 : count;
    }
}
