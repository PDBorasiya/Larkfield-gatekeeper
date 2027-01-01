package com.larkfield.gatekeeper.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

// Live replay coverage: send_at order, duplicates, DEFER retries, consent, and pause.
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:file:gatekeeper-replay?mode=memory&cache=shared"
})
@AutoConfigureMockMvc
class ReplayApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void retryAtRetryAfterReevaluatesDeferredRequest() throws Exception {
        insertActiveMember("M94001");
        allowCampaign("REQ94001A", "M94001", "2026-11-16T12:00:00Z");
        JsonNode deferred = deferCampaign("REQ94001B", "M94001", "2026-11-16T18:00:00Z");
        String retryAfter = deferred.get("retry_after").asText();
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content(requestJson("REQ94001B", "M94001", "campaigns", "in_app",
                                "engagement", "2026-11-16T18:00:00Z", retryAfter)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));
        assertStored("REQ94001B", "ALLOW", "allowed");
    }

    @Test
    void exactDuplicateDeferStillReturnsStoredRetryAfter() throws Exception {
        insertActiveMember("M94002");
        allowCampaign("REQ94002A", "M94002", "2026-11-16T12:00:00Z");
        JsonNode first = deferCampaign("REQ94002B", "M94002", "2026-11-16T18:00:00Z");
        JsonNode second = deferCampaign("REQ94002B", "M94002", "2026-11-16T18:00:00Z");
        assertEquals(first.get("retry_after").asText(), second.get("retry_after").asText());
        assertEquals("DEFER", second.get("outcome").asText());
    }

    @Test
    void storedAllowIsNotRewrittenOnLaterSendAt() throws Exception {
        insertActiveMember("M94003");
        allowCampaign("REQ94003", "M94003", "2026-11-16T12:00:00Z");
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content(requestJson("REQ94003", "M94003", "campaigns", "in_app",
                                "engagement", "2026-11-16T12:00:00Z", "2026-11-17T12:00:00Z")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.decided_at").value("2026-11-16T12:00:00Z"));
        assertStored("REQ94003", "ALLOW", "allowed");
    }

    @Test
    void replayRecordsUniqueRequests() throws Exception {
        insertActiveMember("M94004");
        Path requests = writeRequests(
                requestJson("REQ94004A", "M94004", "transactional", "in_app",
                        "transactional", "2026-11-16T12:00:00Z", "2026-11-16T12:00:00Z"),
                requestJson("REQ94004B", "M94004", "clinical_ops", "in_app",
                        "clinical", "2026-11-16T13:00:00Z", "2026-11-16T13:00:00Z"));
        replay(requests);
        assertEquals(2, countDecisions("M94004"));
        assertStored("REQ94004A", "ALLOW", "allowed");
        assertStored("REQ94004B", "ALLOW", "allowed");
    }

    @Test
    void replayIgnoresExactDuplicateRequestId() throws Exception {
        insertActiveMember("M94005");
        String line = requestJson("REQ94005", "M94005", "transactional", "in_app",
                "transactional", "2026-11-16T12:00:00Z", "2026-11-16T12:00:00Z");
        replay(writeRequests(line, line));
        assertEquals(1, countByRequestId("REQ94005"));
        assertStored("REQ94005", "ALLOW", "allowed");
    }

    @Test
    void replayDecidesInSendAtOrder() throws Exception {
        insertActiveMember("M94006");
        // File order is reverse send_at; caps must still see the 12:00 send first.
        replay(writeRequests(
                requestJson("REQ94006B", "M94006", "campaigns", "in_app",
                        "engagement", "2026-11-16T18:00:00Z", "2026-11-16T18:00:00Z"),
                requestJson("REQ94006A", "M94006", "campaigns", "in_app",
                        "engagement", "2026-11-16T12:00:00Z", "2026-11-16T12:00:00Z")));
        assertStoredDecidedAt("REQ94006A", "ALLOW", "2026-11-16T12:00:00Z");
        // The 18:00 send cannot ALLOW at 18:00; that would mean it was decided before the 12:00 send.
        Integer allowedAtOriginalSend = jdbcTemplate.queryForObject(
                """
                select count(*) from decisions
                where request_id = 'REQ94006B' and outcome = 'ALLOW' and decided_at = '2026-11-16T18:00:00Z'
                """,
                Integer.class);
        assertEquals(0, allowedAtOriginalSend);
    }

    @Test
    void replayRetriesDeferredSends() throws Exception {
        insertActiveMember("M94007");
        replay(writeRequests(
                requestJson("REQ94007A", "M94007", "campaigns", "in_app",
                        "engagement", "2026-11-16T12:00:00Z", "2026-11-16T12:00:00Z"),
                requestJson("REQ94007B", "M94007", "campaigns", "in_app",
                        "engagement", "2026-11-16T18:00:00Z", "2026-11-16T18:00:00Z")));
        assertStored("REQ94007A", "ALLOW", "allowed");
        assertEquals("ALLOW", outcomeOf("REQ94007B"));
        Integer leftoverDefer = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = 'REQ94007B' and outcome = 'DEFER'",
                Integer.class);
        assertEquals(0, leftoverDefer);
    }

    @Test
    void replayHonorsConsentAsOfSendAt() throws Exception {
        insertActiveMember("M94008");
        insertConsent("M94008", "email", "opt_in", "2026-11-01T00:00:00Z");
        insertConsent("M94008", "email", "opt_out", "2026-11-16T14:00:00Z");
        replay(writeRequests(requestJson("REQ94008", "M94008", "campaigns", "email",
                "marketing", "2026-11-16T12:00:00Z", "2026-11-16T15:00:00Z")));
        assertStored("REQ94008", "DENY", "opted_out");
    }

    @Test
    void replayHonorsPauseAsOfSendAt() throws Exception {
        insertActiveMember("M94009");
        replay(writeRequests(requestJson("REQ94009", "M94009", "campaigns", "in_app",
                "engagement", "2026-11-21T14:00:00Z", "2026-11-21T14:00:00Z")));
        assertStored("REQ94009", "DENY", "paused");
    }

    @Test
    void replayExpiresAiWhenSendAtIsSevenDaysLater() throws Exception {
        insertActiveMember("M94010");
        replay(writeRequests(requestJson("REQ94010", "M94010", "ai_assistant", "in_app",
                "engagement", "2026-11-16T12:00:00Z", "2026-11-23T12:00:00Z")));
        assertStored("REQ94010", "DENY", "expired");
    }

    private void replay(Path requests) throws Exception {
        mockMvc.perform(post("/v1/replay")
                        .contentType(APPLICATION_JSON)
                        .content("{\"requests_path\":\"" + requests.toAbsolutePath() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    private Path writeRequests(String... lines) throws Exception {
        Path file = Files.createTempFile("gatekeeper-replay-", ".jsonl");
        Files.write(file, String.join("\n", lines).lines().map(String::trim).toList());
        file.toFile().deleteOnExit();
        return file;
    }

    private void allowCampaign(String requestId, String memberId, String sendAt) throws Exception {
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content(requestJson(requestId, memberId, "campaigns", "in_app",
                                "engagement", sendAt, sendAt)))
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
    }

    private JsonNode deferCampaign(String requestId, String memberId, String sendAt) throws Exception {
        MvcResult result = mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content(requestJson(requestId, memberId, "campaigns", "in_app",
                                "engagement", sendAt, sendAt)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DEFER"))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("data");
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
                {"request_id":"%s","member_id":"%s","source_system":"%s","channel":"%s","category":"%s","requested_at":"%s","send_at":"%s","template_id":"replay_check"}
                """.formatted(requestId, memberId, source, channel, category, requestedAt, sendAt).trim();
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

    private void assertStoredDecidedAt(String requestId, String outcome, String decidedAt) {
        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and decided_at = ?",
                Integer.class,
                requestId,
                outcome,
                decidedAt);
        assertEquals(1, stored);
    }

    private int countDecisions(String memberId) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from decisions where member_id = ?", Integer.class, memberId);
        return count == null ? 0 : count;
    }

    private int countByRequestId(String requestId) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ?", Integer.class, requestId);
        return count == null ? 0 : count;
    }

    private String outcomeOf(String requestId) {
        return jdbcTemplate.queryForObject(
                "select outcome from decisions where request_id = ?", String.class, requestId);
    }
}
