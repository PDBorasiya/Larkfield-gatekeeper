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

    @Test
    void deniesSmsAfterOptOut() throws Exception {
        // M01732 opted out of SMS at 2026-10-20T17:02:00Z; send_at is after that.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ000272",
                                  "member_id": "M01732",
                                  "source_system": "campaigns",
                                  "channel": "sms",
                                  "category": "engagement",
                                  "requested_at": "2026-11-16T02:04:00Z",
                                  "send_at": "2026-11-16T15:04:00Z",
                                  "template_id": "program_news"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("opted_out"));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ000272",
                "DENY",
                "opted_out");
        assertEquals(1, stored);
    }

    @Test
    void allowsSmsWithCurrentOptIn() throws Exception {
        // M02999 opted in to SMS at enrollment and is still opted in at send_at.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ001341",
                                  "member_id": "M02999",
                                  "source_system": "transactional",
                                  "channel": "sms",
                                  "category": "transactional",
                                  "requested_at": "2026-11-16T00:03:44Z",
                                  "send_at": "2026-11-16T00:05:02Z",
                                  "template_id": "kit_shipped"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ001341",
                "ALLOW",
                "allowed");
        assertEquals(1, stored);
    }

    @Test
    void deniesSmsWithoutCurrentOptIn() throws Exception {
        // Replay data has no enrolled SMS send before opt-in, so this uses a sample member.
        insertActiveMemberWithoutConsent("M90001");
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ90001",
                                  "member_id": "M90001",
                                  "source_system": "campaigns",
                                  "channel": "sms",
                                  "category": "engagement",
                                  "requested_at": "2026-11-16T12:00:00Z",
                                  "send_at": "2026-11-16T13:00:00Z",
                                  "template_id": "program_news"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("no_opt_in"));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ90001",
                "DENY",
                "no_opt_in");
        assertEquals(1, stored);
    }

    @Test
    void deniesPushWithoutCurrentOptIn() throws Exception {
        // Replay data has no enrolled push send before opt-in, so this uses a sample member.
        insertActiveMemberWithoutConsent("M90002");
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ90002",
                                  "member_id": "M90002",
                                  "source_system": "ai_assistant",
                                  "channel": "push",
                                  "category": "engagement",
                                  "requested_at": "2026-11-16T12:00:00Z",
                                  "send_at": "2026-11-16T13:00:00Z",
                                  "template_id": "meal_log_nudge"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("no_opt_in"));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ90002",
                "DENY",
                "no_opt_in");
        assertEquals(1, stored);
    }

    @Test
    void allowsEmailWithCurrentOptIn() throws Exception {
        // M01611 opted in to email at enrollment and is still opted in at send_at.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ001364",
                                  "member_id": "M01611",
                                  "source_system": "transactional",
                                  "channel": "email",
                                  "category": "transactional",
                                  "requested_at": "2026-11-16T00:06:57Z",
                                  "send_at": "2026-11-16T00:07:02Z",
                                  "template_id": "appointment_confirmed"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ001364",
                "ALLOW",
                "allowed");
        assertEquals(1, stored);
    }

    @Test
    void allowsPushWithCurrentOptIn() throws Exception {
        // M01689 opted in to push at enrollment and is still opted in at send_at.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ000832",
                                  "member_id": "M01689",
                                  "source_system": "ai_assistant",
                                  "channel": "push",
                                  "category": "engagement",
                                  "requested_at": "2026-11-16T00:07:18Z",
                                  "send_at": "2026-11-16T00:09:18Z",
                                  "template_id": "meal_log_nudge"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ000832",
                "ALLOW",
                "allowed");
        assertEquals(1, stored);
    }

    @Test
    void deniesPushAfterOptOut() throws Exception {
        // M03001 opted out of push at 2026-11-06T23:46:00Z; send_at is after that.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ004889",
                                  "member_id": "M03001",
                                  "source_system": "ai_assistant",
                                  "channel": "push",
                                  "category": "engagement",
                                  "requested_at": "2026-11-19T01:15:16Z",
                                  "send_at": "2026-11-19T01:20:16Z",
                                  "template_id": "check_in"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("opted_out"));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ004889",
                "DENY",
                "opted_out");
        assertEquals(1, stored);
    }

    @Test
    void allowsCallWithoutOptOut() throws Exception {
        // Call is allowed unless opted out; M03549 has no call consent events.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ001196",
                                  "member_id": "M03549",
                                  "source_system": "clinical_ops",
                                  "channel": "call",
                                  "category": "clinical",
                                  "requested_at": "2026-11-16T00:51:54Z",
                                  "send_at": "2026-11-16T01:12:54Z",
                                  "template_id": "refill_due",
                                  "override_requested_by": "dr.lindqvist"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ001196",
                "ALLOW",
                "allowed");
        assertEquals(1, stored);
    }

    @Test
    void deniesCallAfterOptOut() throws Exception {
        // M01233 opted out of call at 2026-11-03T16:58:00Z; send_at is after that.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ001166",
                                  "member_id": "M01233",
                                  "source_system": "coach",
                                  "channel": "call",
                                  "category": "engagement",
                                  "requested_at": "2026-11-16T21:01:40Z",
                                  "send_at": "2026-11-16T22:33:40Z",
                                  "template_id": "coach_call"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("opted_out"));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ001166",
                "DENY",
                "opted_out");
        assertEquals(1, stored);
    }

    @Test
    void returnsOriginalDecisionForDuplicateRequestId() throws Exception {
        // REQ001294 appears twice in the replay stream; the second POST must not create another row.
        String body = """
                {
                  "request_id": "REQ001294",
                  "member_id": "M04744",
                  "source_system": "transactional",
                  "channel": "email",
                  "category": "transactional",
                  "requested_at": "2026-11-16T01:17:20Z",
                  "send_at": "2026-11-16T01:17:54Z",
                  "template_id": "appointment_confirmed"
                }
                """;
        mockMvc.perform(post("/v1/decisions").contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));
        // A later consent change must not rewrite the stored decision for the same request_id.
        jdbcTemplate.update(
                """
                insert into consent_events (member_id, channel, event, occurred_at, source)
                values ('M04744', 'email', 'opt_out', '2026-11-16T01:17:30Z', 'email_unsubscribe_link')
                """);
        mockMvc.perform(post("/v1/decisions").contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.request_id").value("REQ001294"))
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ?",
                Integer.class,
                "REQ001294");
        assertEquals(1, stored);
    }

    @Test
    void deniesEngagementSendDuringOpsPause() throws Exception {
        // REQ006923 send_at is inside the 2026-11-21 engagement pause; other rules would ALLOW.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ006923",
                                  "member_id": "M01445",
                                  "source_system": "campaigns",
                                  "channel": "email",
                                  "category": "engagement",
                                  "requested_at": "2026-11-21T02:12:00Z",
                                  "send_at": "2026-11-21T15:55:00Z",
                                  "template_id": "we_miss_you"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.request_id").value("REQ006923"))
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("paused"))
                .andExpect(jsonPath("$.error").value((Object) null));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ006923",
                "DENY",
                "paused");
        assertEquals(1, stored);
    }

    @Test
    void allowsEngagementSendAfterOpsResume() throws Exception {
        // REQ007134 send_at is after the 2026-11-21T16:31:00Z resume; engagement may send again.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ007134",
                                  "member_id": "M03285",
                                  "source_system": "campaigns",
                                  "channel": "email",
                                  "category": "engagement",
                                  "requested_at": "2026-11-21T02:12:00Z",
                                  "send_at": "2026-11-21T16:33:00Z",
                                  "template_id": "we_miss_you"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.request_id").value("REQ007134"))
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"))
                .andExpect(jsonPath("$.error").value((Object) null));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ007134",
                "ALLOW",
                "allowed");
        assertEquals(1, stored);
    }

    @Test
    void allowsTransactionalSendDuringEngagementPause() throws Exception {
        // REQ008145 is transactional during the engagement pause; scoped kill switch must not block it.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ008145",
                                  "member_id": "M04472",
                                  "source_system": "transactional",
                                  "channel": "email",
                                  "category": "transactional",
                                  "requested_at": "2026-11-21T13:49:40Z",
                                  "send_at": "2026-11-21T13:51:19Z",
                                  "template_id": "kit_shipped"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ008145",
                "ALLOW",
                "allowed");
        assertEquals(1, stored);
    }

    @Test
    void deniesOptOutBeforeKillSwitchDuringPause() throws Exception {
        // Consent is checked before the kill switch; opted-out engagement stays opted_out, not paused.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ007280",
                                  "member_id": "M01896",
                                  "source_system": "campaigns",
                                  "channel": "email",
                                  "category": "engagement",
                                  "requested_at": "2026-11-21T02:12:00Z",
                                  "send_at": "2026-11-21T14:21:00Z",
                                  "template_id": "we_miss_you"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("opted_out"));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ007280",
                "DENY",
                "opted_out");
        assertEquals(1, stored);
    }

    @Test
    void deniesAiAssistantGlp1SendDuringScopedPause() throws Exception {
        // REQ014329 is AI assistant to a GLP-1 member during the 2026-11-26 scoped pause.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ014329",
                                  "member_id": "M01147",
                                  "source_system": "ai_assistant",
                                  "channel": "in_app",
                                  "category": "engagement",
                                  "requested_at": "2026-11-26T09:54:05Z",
                                  "send_at": "2026-11-26T09:55:05Z",
                                  "template_id": "meal_log_nudge"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("DENY"))
                .andExpect(jsonPath("$.data.reason").value("paused"));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ014329",
                "DENY",
                "paused");
        assertEquals(1, stored);
    }

    @Test
    void allowsAiAssistantNonGlp1SendDuringScopedPause() throws Exception {
        // REQ014509 is AI assistant to a WEIGHT member; the GLP-1 pause must not block it.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ014509",
                                  "member_id": "M00463",
                                  "source_system": "ai_assistant",
                                  "channel": "in_app",
                                  "category": "engagement",
                                  "requested_at": "2026-11-26T09:20:03Z",
                                  "send_at": "2026-11-26T09:22:03Z",
                                  "template_id": "weigh_in_reminder"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ014509",
                "ALLOW",
                "allowed");
        assertEquals(1, stored);
    }

    @Test
    void allowsCampaignEngagementDuringAiPause() throws Exception {
        // REQ014003 is a campaign engagement send during the AI/GLP-1 pause; that pause is not global.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ014003",
                                  "member_id": "M02963",
                                  "source_system": "campaigns",
                                  "channel": "email",
                                  "category": "engagement",
                                  "requested_at": "2026-11-26T02:01:00Z",
                                  "send_at": "2026-11-26T16:10:00Z",
                                  "template_id": "we_miss_you"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ014003",
                "ALLOW",
                "allowed");
        assertEquals(1, stored);
    }

    @Test
    void allowsAiAssistantGlp1SendAfterScopedResume() throws Exception {
        // REQ015989 send_at is after the 2026-11-27T10:12:00Z AI/GLP-1 resume.
        mockMvc.perform(post("/v1/decisions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "request_id": "REQ015989",
                                  "member_id": "M02593",
                                  "source_system": "ai_assistant",
                                  "channel": "in_app",
                                  "category": "engagement",
                                  "requested_at": "2026-11-27T10:13:31Z",
                                  "send_at": "2026-11-27T10:18:31Z",
                                  "template_id": "check_in"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("ALLOW"))
                .andExpect(jsonPath("$.data.reason").value("allowed"));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from decisions where request_id = ? and outcome = ? and reason = ?",
                Integer.class,
                "REQ015989",
                "ALLOW",
                "allowed");
        assertEquals(1, stored);
    }

    // Sample member for consent gaps that the take-home replay never produces.
    private void insertActiveMemberWithoutConsent(String memberId) {
        jdbcTemplate.update(
                """
                insert into members (
                    member_id, client_id, program, enrolled_at, status, status_changed_at, timezone, device_os
                ) values (?, 'C01', 'WEIGHT', '2026-11-01T00:00:00Z', 'active', null, 'America/New_York', 'ios')
                """,
                memberId);
    }
}
