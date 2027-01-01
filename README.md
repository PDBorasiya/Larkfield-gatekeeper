# Gatekeeper

Contact-policy service for Larkfield outreach. Every send request is decided, recorded, and visible to Ops.

This zip is meant to run as a packaged Spring Boot jar. You do not need Maven to start it.

## What to put in the zip

- `gatekeeper-0.1.0.jar` — packaged app
- `README.md` — this file
- `PLAN.md` — plan written before implementation
- `DECISIONS.md` — five-decision record
- `ai-session-logs/` — exported Cursor transcripts
- the Larkfield take-home `data/` directory, or tell the reviewer where that data already lives

Do not rely on a local `gatekeeper.db`. The app creates a fresh SQLite file on first start.

## Requirements

- Java 21 or newer (`java -version`)
- The take-home data files:
  - `members.csv`
  - `consent_events.csv`
  - `control_events.jsonl`
  - `outreach_requests.jsonl` (needed only for replay)

## Build the jar (only if the zip does not already include it)

From the repo root:

```bash
./mvnw -DskipTests package
```

The jar is `target/gatekeeper-0.1.0.jar`.

## Run the packaged app

Set the three data paths, then start the jar from the directory where you want `gatekeeper.db` created.

```bash
export DATA_DIR=/absolute/path/to/larkfield-platform-takehome/data

MEMBERS_CSV="$DATA_DIR/members.csv" \
CONSENT_CSV="$DATA_DIR/consent_events.csv" \
CONTROL_EVENTS="$DATA_DIR/control_events.jsonl" \
java -jar gatekeeper-0.1.0.jar
```

If the jar is still in `target/`, use `java -jar target/gatekeeper-0.1.0.jar`.

Wait until the log says `Started GatekeeperApplication`. The app listens on port 8080.

Open [http://localhost:8080](http://localhost:8080) for the Ops page: outcome counts, kill switch, AI/SMS volume, and paged recent decisions.

Startup loads members, consent, and control events into SQLite once. Later starts reuse `gatekeeper.db` in the current directory.

## Replay the request stream

In a second terminal, after the app is up:

```bash
curl -sS -X POST http://localhost:8080/v1/replay \
  -H 'Content-Type: application/json' \
  -d "{\"requests_path\":\"$DATA_DIR/outreach_requests.jsonl\"}"
```

Replay reads the jsonl as live traffic: unique `request_id`s in `send_at` order, exact duplicates skipped, leftover `DEFER` rows retried at `retry_after`. Then refresh the Ops page.

A full 19k-row replay can take a few minutes.

## Other ways to call it

Decide and record:

```bash
curl -sS -X POST http://localhost:8080/v1/decisions \
  -H 'Content-Type: application/json' \
  -d '{
    "request_id": "REQ-DEMO-1",
    "member_id": "M00001",
    "source_system": "transactional",
    "channel": "in_app",
    "category": "transactional",
    "requested_at": "2026-11-16T12:00:00Z",
    "send_at": "2026-11-16T12:00:00Z",
    "template_id": "demo"
  }'
```

Preview without recording: `POST /v1/checks` with the same body.

Look up a recorded decision: `GET /v1/decisions/REQ-DEMO-1`.

Ops kill switch:

```bash
curl -sS -X POST http://localhost:8080/v1/ops/control \
  -H 'Content-Type: application/json' \
  -d '{"action":"pause","actor":"ops","note":"Stop all sending","occurred_at":"2026-11-30T12:00:00Z"}'
```

Resume with `"action":"resume"`. A global pause denies later sends, including clinical. Resume does not rewrite decisions already stored.

MCP tools `check_outreach` and `get_decision` are served at `POST /mcp`. They call the HTTP check endpoints and do not write decisions.

## Tests

```bash
./mvnw test
```

## What's missing

- No sender: Gatekeeper decides and records; the calling service retries `DEFER` at `retry_after`.
- The Ops page is intentionally simple. A full frontend is out of scope for this assignment.
- Retries beyond `retry_after`, circuit breaking, metrics, and tracing are deferred. They were outside the assignment scope and time box.
- No auth on HTTP or MCP.
- Ops lists decisions 20 at a time; there is no search or filter.
- Replay accepts a filesystem path from the caller.
- Caps are not seeded from `outreach_log`.
- Member quiet hours are not stored; retries use assumed local 09:00–20:00.
- Quality-gate plugins beyond `mvn verify` / tests are not configured.

A full live replay of 19,201 unique requests finished with 17,892 `ALLOW` and 1,309 `DENY`. Decision rationale and the other stakeholder numbers are in `DECISIONS.md`.

## Time spent

About 4 hours, including the plan, TDD slices, live replay, MCP, and the Ops page.
