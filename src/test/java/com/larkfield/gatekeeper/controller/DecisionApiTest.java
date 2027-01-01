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

// HTTP contract tests: callers send JSON, not Java entities.
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:file:gatekeeper-slice1?mode=memory&cache=shared"
})
@AutoConfigureMockMvc
class DecisionApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void recordsAllowForValidOutreachRequest() throws Exception {
        // M01661 is active and already enrolled at send_at.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ000730",
                                  "member_id": "M01661",
                                  "source_system": "ai_assistant",
                                  "channel": "in_app",
                                  "category": "engagement",
                                  "requested_at": "2026-11-16T00:03:31Z",
                                  "send_at": "2026-11-16T00:05:31Z",
                                  "template_id": "weigh_in_reminder"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.request_id").value("REQ000730"))
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"))
                .andExpect(jsonPath("$.error").value((Object) null));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ000730",
                "ALLOW",
                "allowed");
        assertEquals(1, stored);
    }

    @Test
    void returnsErrorEnvelopeForMalformedJson() throws Exception {
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").value((Object) null))
                .andExpect(jsonPath("$.error.code").value("invalid_request"))
                .andExpect(jsonPath("$.error.message").value("Request body is missing or malformed"));
    }

    @Test
    void deniesTerminatedMemberAfterStatusChange() throws Exception {
        // M00062 terminated at 2026-11-16T14:00:00Z; send_at is after that.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ003163",
                                  "member_id": "M00062",
                                  "source_system": "campaigns",
                                  "channel": "email",
                                  "category": "marketing",
                                  "requested_at": "2026-11-18T02:08:00Z",
                                  "send_at": "2026-11-18T13:01:00Z",
                                  "template_id": "weekly_tips"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.request_id").value("REQ003163"))
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("terminated"))
                .andExpect(jsonPath("$.error").value((Object) null));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ003163",
                "DENY",
                "terminated");
        assertEquals(1, stored);
    }

    @Test
    void deniesDeletedMemberAfterStatusChange() throws Exception {
        // M00758 deleted at 2026-10-18T22:00:00Z; send_at is after that.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ007177",
                                  "member_id": "M00758",
                                  "source_system": "campaigns",
                                  "channel": "email",
                                  "category": "engagement",
                                  "requested_at": "2026-11-21T02:12:00Z",
                                  "send_at": "2026-11-21T22:24:00Z",
                                  "template_id": "weekly_tips"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.request_id").value("REQ007177"))
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("deleted"))
                .andExpect(jsonPath("$.error").value((Object) null));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ007177",
                "DENY",
                "deleted");
        assertEquals(1, stored);
    }

    @Test
    void deniesRequestBeforeMemberEnrolled() throws Exception {
        // M01548 enrolled at 2026-11-16T14:07:43Z; send_at is earlier that day.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ001238",
                                  "member_id": "M01548",
                                  "source_system": "transactional",
                                  "channel": "email",
                                  "category": "transactional",
                                  "requested_at": "2026-11-16T00:07:56Z",
                                  "send_at": "2026-11-16T00:08:39Z",
                                  "template_id": "kit_shipped"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.request_id").value("REQ001238"))
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("not_enrolled"))
                .andExpect(jsonPath("$.error").value((Object) null));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ001238",
                "DENY",
                "not_enrolled");
        assertEquals(1, stored);
    }

    @Test
    void deniesEmailAfterOptOut() throws Exception {
        // M02596 opted out of email at 2026-10-21T22:54:00Z; send_at is after that.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ000202",
                                  "member_id": "M02596",
                                  "source_system": "campaigns",
                                  "channel": "email",
                                  "category": "engagement",
                                  "requested_at": "2026-11-16T02:04:00Z",
                                  "send_at": "2026-11-16T13:10:00Z",
                                  "template_id": "weekly_tips"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.request_id").value("REQ000202"))
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("opted_out"))
                .andExpect(jsonPath("$.error").value((Object) null));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ000202",
                "DENY",
                "opted_out");
        assertEquals(1, stored);
    }

    @Test
    void deniesEmailWithoutCurrentOptIn() throws Exception {
        // M01580 email opt-in is 2026-11-17T22:09:25Z; send_at is 25s earlier.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ001893",
                                  "member_id": "M01580",
                                  "source_system": "campaigns",
                                  "channel": "email",
                                  "category": "marketing",
                                  "requested_at": "2026-11-17T02:00:00Z",
                                  "send_at": "2026-11-17T22:09:00Z",
                                  "template_id": "weigh_in_reminder"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.request_id").value("REQ001893"))
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("no_opt_in"))
                .andExpect(jsonPath("$.error").value((Object) null));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ001893",
                "DENY",
                "no_opt_in");
        assertEquals(1, stored);
    }
}
