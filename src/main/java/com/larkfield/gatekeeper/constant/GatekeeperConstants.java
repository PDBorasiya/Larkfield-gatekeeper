package com.larkfield.gatekeeper.constant;

import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;

// Shared outcome, reason, channel, cap, and error values used across layers.
public final class GatekeeperConstants {

    private GatekeeperConstants() {
    }

    public static final String ALLOW = "ALLOW";
    public static final String DENY = "DENY";
    public static final String DEFER = "DEFER";

    public static final String ALLOWED = "allowed";
    public static final String NOT_ENROLLED = "not_enrolled";
    public static final String TERMINATED = "terminated";
    public static final String DELETED = "deleted";
    public static final String OPTED_OUT = "opted_out";
    public static final String NO_OPT_IN = "no_opt_in";
    public static final String PAUSED = "paused";
    public static final String DAILY_CAP = "daily_cap";
    public static final String WEEKLY_CAP = "weekly_cap";
    public static final String MARKETING_GUARANTEE = "marketing_guarantee";
    public static final String EXPIRED = "expired";

    public static final String OPT_OUT = "opt_out";
    public static final String OPT_IN = "opt_in";
    public static final String PAUSE = "pause";

    public static final String EMAIL = "email";
    public static final String SMS = "sms";
    public static final String PUSH = "push";

    public static final String ENGAGEMENT = "engagement";
    public static final String CLINICAL = "clinical";
    public static final String TRANSACTIONAL = "transactional";
    public static final String MARKETING = "marketing";

    public static final String CAMPAIGNS = "campaigns";
    public static final String AI_ASSISTANT = "ai_assistant";
    public static final String COACH = "coach";
    public static final String GLP1 = "GLP1";

    public static final String ENGAGEMENT_PAUSE_NOTE = "engagement";
    public static final String AI_PAUSE_NOTE = "AI assistant";
    public static final String GLP1_PAUSE_NOTE = "GLP-1";

    public static final String DEFAULT_ACTOR = "ops";
    public static final String NOT_FOUND = "not_found";
    public static final String NOT_FOUND_MESSAGE = "No recorded decision for that request_id";
    public static final String INVALID_REQUEST = "invalid_request";
    public static final String INVALID_REQUEST_MESSAGE = "Request body is missing or malformed";
    public static final String INTERNAL_ERROR = "internal_error";
    public static final String INTERNAL_ERROR_MESSAGE = "An unexpected error occurred";

    public static final Duration DAILY_WINDOW = Duration.ofHours(24);
    public static final Duration WEEKLY_WINDOW = Duration.ofDays(7);
    public static final int CAMPAIGN_DAILY_CAP = 1;
    public static final int CAMPAIGN_WEEKLY_CAP = 3;
    public static final int AI_DAILY_CAP = 1;
    public static final int AI_WEEKLY_CAP = 3;
    public static final int COACH_DAILY_CAP = 2;
    public static final int COACH_WEEKLY_CAP = 5;
    public static final int RECENT_PAGE_SIZE = 20;
    public static final int MEMBER_CSV_COLUMNS = 8;
    public static final int CONSENT_CSV_COLUMNS = 5;

    public static final ZoneId DEFAULT_ZONE = ZoneId.of("America/New_York");
    public static final LocalTime WINDOW_START = LocalTime.of(9, 0);
    public static final LocalTime WINDOW_END = LocalTime.of(20, 0);
}
