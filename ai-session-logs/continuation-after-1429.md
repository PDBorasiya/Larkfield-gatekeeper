# Continuation after Cursor jsonl flush

Cursor last flushed the main jsonl at 2027-01-01 2:29 PM ET. The turns below are from the same conversation after that flush.

## 2:29 PM — extract constants and utils

User asked to move shared static strings into one file and put utility methods in util files so services keep only service concerns.

Done:

- `src/main/java/com/larkfield/gatekeeper/constant/GatekeeperConstants.java`
- `src/main/java/com/larkfield/gatekeeper/util/RetryWindow.java`
- `src/main/java/com/larkfield/gatekeeper/util/PauseScope.java`
- `src/main/java/com/larkfield/gatekeeper/util/CsvValues.java`

Callers rewired: DecisionService, OpsService, ReplayService, MemberCsvLoader, ConsentCsvLoader, DecisionController, GlobalExceptionHandler.

Verification: `mvn verify` 103/103. Smoke on port 8082: ALLOW, 404 `not_found`, 400 `invalid_request`, pause DENY `paused`, daily-cap DEFER.

## 2:35 PM — are remaining helpers utils, and should the else-if chain be Strategy?

User asked whether `countAllows`, `dailyCap`, and `weeklyCap` are utils, and whether `applyContactRules` should become Strategy. They asked to check options, not necessarily implement.

Answer given:

- `countAllows` is a repository query and belongs with the service.
- `dailyCap` / `weeklyCap` / `isCapped` are policy lookups, not generic utils.
- The else-if chain is an ordered first-deny pipeline. Strategy is a poor fit. A rule-class chain is feasible later if many new rules appear.
- Recommended design: keep DecisionService as the ordered pipeline.

User then asked what a good code design would be. Same recommendation.

## 2:39 PM — leave code, copy session logs

User chose to leave the policy code as it is, and to copy this conversation's session notes into the repo because the assignment requires AI session logs.

Policy code was left unchanged. Transcripts were copied into `ai-session-logs/`.
