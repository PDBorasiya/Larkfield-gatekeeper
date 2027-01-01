# Five-decision record

The five choices that most changed what Gatekeeper allows, denies, or records.

Numbers below come from two labeled sources:

- **Plan replay:** the exploratory model in `PLAN.md`, run before implementation.
- **Live replay:** `POST /v1/replay` of `outreach_requests.jsonl` on 2027-01-01 against a fresh SQLite file. That run recorded 19,201 unique `request_id`s, then retried leftover `DEFER`s. Final stored outcomes: 17,892 `ALLOW`, 1,309 `DENY`, 0 leftover `DEFER`.

Plan-replay allows were 17,836. Live-replay allows were 17,892. Both figures are reported as measured. They are not forced to match.

## 1. Decide at contact time, using history as of that time

**Decision.** Evaluate enrollment, status, consent, and the kill switch at `send_at`, or at the retry time. `members.csv` is an end snapshot, so a later termination does not block an earlier send.

**Alternatives.** Use the member's current status and consent only. Or decide at `requested_at`.

**Why.** Plan data facts: 340 requests have `send_at` before `enrolled_at`. 87 consent changes happen between `requested_at` and `send_at`. Compliance needs the record of why a member was contacted at that time, not today's snapshot.

## 2. Email, SMS, and push need a current opt-in; call and in-app do not

**Decision.** A channel opt-out is never contacted on that channel. Email, SMS, and push also need a current opt-in. Call and in-app may send unless the member opted out.

**Alternatives.** Require opt-in on every channel, including call. Or treat missing consent as allow for every channel.

**Why.** Call consent in the data is 16 opt-outs only. Plan replay: requiring call opt-in would block almost all 1,777 call requests. Missing email/SMS/push consent is not permission to market.

## 3. Independent caps, daily defer, weekly deny, and one marketing send per rolling 7 days

**Decision.** Campaigns, AI, and coach each keep their own 24h and 7d budgets. Clinical and transactional skip caps, and still obey opt-out, status, and the kill switch. A daily-cap miss is `DEFER`. A weekly-cap miss is `DENY`. One marketing `ALLOW` is guaranteed per member per rolling 7 days, and that guarantee still cannot bypass opt-out, status, or the kill switch.

**Alternatives.** One shared 1/day and 5/week budget. Deny every cap miss. Defer weekly misses too. Let growth or `override_requested_by` bypass caps.

**Why.** This is the stakeholder balance:

- Growth is delayed more than dropped. Plan replay: deny-only caps allow 17,277; independent caps plus defer allow 17,836. Live replay ended at 17,892 allows of 19,201 unique requests.
- Marketing reach stays high. Live replay: 2,698 of 2,835 members with a marketing request still received at least one marketing `ALLOW`. 123 stored allows have reason `marketing_guarantee`.
- Campaigns stay close to original volume. Live replay: campaigns 8,911 unique requests → 8,143 allows. Plan replay had modeled 8,097.
- Finance volume stays bounded. Live replay: AI 4,480 → 4,181 allows; SMS 4,285 → 3,932 allows. Plan replay had modeled AI 4,171 and SMS 3,917.
- Clinical is not throttled by caps. Live replay: clinical 630 → 602 allows; the 28 denials are `not_enrolled` 10, `opted_out` 8, `terminated` 8, `deleted` 2.
- Support sees less stacking in the plan model: members whose busiest 24h hit 3+ messages 497 → 287; members at 5 in 24h 1 → 0. Those two support figures are plan-replay numbers, not recomputed from the live SQLite file.
- Independent source budgets let one cap change later without retuning the others. Plan replay: a shared 1/day and 5/week budget would allow only 15,123 sends, versus 17,836 under independent caps.

## 4. Callers retry `DEFER`; Gatekeeper does not send

**Decision.** The first decision for a `request_id` is the record. An exact duplicate returns that stored row. A stored `ALLOW` or `DENY` is never rewritten. A daily-cap miss returns `DEFER` plus a jittered `retry_after` inside assumed local 09:00–20:00. The calling service retries. Gatekeeper does not deliver the message.

**Alternatives.** Build a sender and retry inside this service. Return `DEFER` with no retry time. Retry every deferred send at the same clock time. Always re-decide duplicates.

**Why.** The assignment is decide, expose, show, replay. A sender would add delivery, retries, and provider failure handling that this service does not own. `retry_after` tells the caller when to come back. Jitter spreads those retries so they do not all land on the same second. The request file has 288 exact duplicates, so idempotency keeps a retry from burning a cap twice. Live replay retried stored `DEFER`s and finished with 0 leftover `DEFER` rows.

## 5. MCP checks without consuming a cap; Ops can still stop sending

**Decision.** AI agents call MCP tools `check_outreach` and `get_decision`. Those tools preview or read a recorded decision. They do not write the decisions table and do not burn a rolling cap. The live Ops button writes an unscoped pause onto the same control-event log used by historical scoped pauses.

**Alternatives.** Let agents call `POST /v1/decisions` and consume caps while checking. Give MCP write tools. Keep the kill switch as an in-memory flag separate from `control_events.jsonl`.

**Why.** Agents need to ask before they act, including at higher agent volume, without changing the member's remaining budget. Caps stay reserved for actual decide calls. Ops still has the required immediate stop. Historical notes stay scoped, so the 2026-11-21 engagement pause does not block transactional sends.

## Deferred on purpose

These were left out because the assignment scope and time box did not need them:

- A full Ops product UI. The assignment asked for a simple view. The current page shows counts, kill switch, AI/SMS volume, and paged decisions.
- Enterprise delivery machinery: client retries beyond `retry_after`, circuit breaking, metrics/tracing, queues, and a second database.
- Auth, search/filter on the Ops list, and seeding caps from `outreach_log`.
