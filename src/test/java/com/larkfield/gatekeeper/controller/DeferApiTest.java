package com.larkfield.gatekeeper.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

// Daily-cap DEFER coverage: retry_after, local daytime window, timezone fallback, and jitter.
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:file:gatekeeper-defer?mode=memory&cache=shared"
})
@AutoConfigureMockMvc
class DeferApiTest {

    private static final LocalTime WINDOW_START = LocalTime.of(9, 0);
    private static final LocalTime WINDOW_END = LocalTime.of(20, 0);
    private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");
    private static final ZoneId PHOENIX = ZoneId.of("America/Phoenix");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void deferIncludesRetryAfter() throws Exception {
        insertMember("M92001", "America/New_York");
        allowCampaign("REQ92001A", "M92001", "2026-11-16T12:00:00Z");
        JsonNode data = deferCampaign("REQ92001B", "M92001", "2026-11-16T18:00:00Z");
        assertEquals("DEFER", data.get("outcome").asText());
        assertEquals("daily_cap", data.get("reason").asText());
        assertNotNull(data.get("retry_after"));
        assertFalse(data.get("retry_after").isNull());
        assertStoredRetry("REQ92001B", data.get("retry_after").asText());
    }

    @Test
    void retryAfterIsAfterSendAt() throws Exception {
        insertMember("M92002", "America/New_York");
        allowCampaign("REQ92002A", "M92002", "2026-11-16T12:00:00Z");
        JsonNode data = deferCampaign("REQ92002B", "M92002", "2026-11-16T18:00:00Z");
        Instant retryAfter = Instant.parse(data.get("retry_after").asText());
        assertTrue(retryAfter.isAfter(Instant.parse("2026-11-16T18:00:00Z")));
    }

    @Test
    void retryAfterFallsInNewYorkDaytimeWindow() throws Exception {
        insertMember("M92003", "America/New_York");
        allowCampaign("REQ92003A", "M92003", "2026-11-16T12:00:00Z");
        JsonNode data = deferCampaign("REQ92003B", "M92003", "2026-11-16T18:00:00Z");
        assertInLocalWindow(data.get("retry_after").asText(), NEW_YORK);
    }

    @Test
    void retryAfterUsesPhoenixLocalWindow() throws Exception {
        insertMember("M92004", "America/Phoenix");
        allowCampaign("REQ92004A", "M92004", "2026-11-16T12:00:00Z");
        JsonNode data = deferCampaign("REQ92004B", "M92004", "2026-11-16T18:00:00Z");
        assertInLocalWindow(data.get("retry_after").asText(), PHOENIX);
    }

    @Test
    void blankTimezoneUsesNewYorkWindow() throws Exception {
        insertMember("M92005", null);
        allowCampaign("REQ92005A", "M92005", "2026-11-16T12:00:00Z");
        JsonNode data = deferCampaign("REQ92005B", "M92005", "2026-11-16T18:00:00Z");
        assertInLocalWindow(data.get("retry_after").asText(), NEW_YORK);
    }

    @Test
    void retryAfterWaitsUntilDailyCapCanClear() throws Exception {
        insertMember("M92006", "America/New_York");
        allowCampaign("REQ92006A", "M92006", "2026-11-16T12:00:00Z");
        JsonNode data = deferCampaign("REQ92006B", "M92006", "2026-11-16T18:00:00Z");
        Instant retryAfter = Instant.parse(data.get("retry_after").asText());
        // The 12:00Z allow leaves the rolling 24h window at 12:00Z the next day.
        assertFalse(retryAfter.isBefore(Instant.parse("2026-11-17T12:00:00Z")));
    }

    @Test
    void eveningDeferRetriesInNextLocalDaytimeWindow() throws Exception {
        insertMember("M92007", "America/New_York");
        allowCampaign("REQ92007A", "M92007", "2026-11-16T12:00:00Z");
        // 2026-11-17T01:30:00Z is 20:30 America/New_York on Nov 16.
        JsonNode data = deferCampaign("REQ92007B", "M92007", "2026-11-17T01:30:00Z");
        Instant retryAfter = Instant.parse(data.get("retry_after").asText());
        assertInLocalWindow(data.get("retry_after").asText(), NEW_YORK);
        assertFalse(retryAfter.isBefore(Instant.parse("2026-11-17T12:00:00Z")));
    }

    @Test
    void allowResponseHasNoRetryAfter() throws Exception {
        insertMember("M92008", "America/New_York");
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content(requestJson("REQ92008", "M92008", "campaigns", "2026-11-16T12:00:00Z")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.retry_after").value((Object) null));
    }

    @Test
    void weeklyCapDenyHasNoRetryAfter() throws Exception {
        insertMember("M92009", "America/New_York");
        allowCampaign("REQ92009A", "M92009", "2026-11-16T12:00:00Z");
        allowCampaign("REQ92009B", "M92009", "2026-11-17T13:00:00Z");
        allowCampaign("REQ92009C", "M92009", "2026-11-18T14:00:00Z");
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content(requestJson("REQ92009D", "M92009", "campaigns", "2026-11-19T15:00:00Z")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("weekly_cap"))
                .andExpect(jsonPath("$.data.retry_after").value((Object) null));
    }

    @Test
    void duplicateDeferReturnsSameRetryAfter() throws Exception {
        insertMember("M92010", "America/New_York");
        allowCampaign("REQ92010A", "M92010", "2026-11-16T12:00:00Z");
        JsonNode first = deferCampaign("REQ92010B", "M92010", "2026-11-16T18:00:00Z");
        JsonNode second = deferCampaign("REQ92010B", "M92010", "2026-11-16T18:00:00Z");
        assertEquals(first.get("retry_after").asText(), second.get("retry_after").asText());
        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ?", Integer.class, "REQ92010B");
        assertEquals(1, stored);
    }

    private void allowCampaign(String requestId, String memberId, String sendAt) throws Exception {
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content(requestJson(requestId, memberId, "campaigns", sendAt)))
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"));
    }

    private JsonNode deferCampaign(String requestId, String memberId, String sendAt) throws Exception {
        MvcResult result = mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content(requestJson(requestId, memberId, "campaigns", sendAt)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DEFER"))
                .andReturn();
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsString()).get("data");
        assertNotNull(data.get("retry_after"));
        assertFalse(data.get("retry_after").isNull());
        return data;
    }

    private static void assertInLocalWindow(String retryAfter, ZoneId zone) {
        ZonedDateTime local = Instant.parse(retryAfter).atZone(zone);
        LocalTime time = local.toLocalTime();
        assertFalse(time.isBefore(WINDOW_START));
        assertTrue(time.isBefore(WINDOW_END));
    }

    private static String requestJson(String requestId, String memberId, String source, String sendAt) {
        return """
                {
                  "request_id": "%s",
                  "member_id": "%s",
                  "source_system": "%s",
                  "channel": "in_app",
                  "category": "engagement",
                  "requested_at": "%s",
                  "send_at": "%s",
                  "template_id": "defer_check"
                }
                """.formatted(requestId, memberId, source, sendAt, sendAt);
    }

    private void insertMember(String memberId, String timezone) {
        jdbcTemplate.update(
                """
                insert into members (
                    member_id, client_id, program, enrolled_at, status, status_changed_at, timezone, device_os
                ) values (?, 'C01', 'WEIGHT', '2026-11-01T00:00:00Z', 'active', null, ?, 'ios')
                """,
                memberId,
                timezone);
    }

    private void assertStoredRetry(String requestId, String retryAfter) {
        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and retry_after = ?",
                Integer.class,
                requestId,
                retryAfter);
        assertEquals(1, stored);
    }
}
