package com.larkfield.gatekeeper.util;

import static com.larkfield.gatekeeper.constant.GatekeeperConstants.AI_PAUSE_NOTE;
import static com.larkfield.gatekeeper.constant.GatekeeperConstants.ENGAGEMENT_PAUSE_NOTE;
import static com.larkfield.gatekeeper.constant.GatekeeperConstants.GLP1_PAUSE_NOTE;

// Interprets historical control-note text as a scoped or global pause.
public final class PauseScope {

    private PauseScope() {
    }

    public static boolean isEngagementPause(String note) {
        return text(note).contains(ENGAGEMENT_PAUSE_NOTE);
    }

    public static boolean isAiGlp1Pause(String note) {
        String value = text(note);
        return value.contains(AI_PAUSE_NOTE) && value.contains(GLP1_PAUSE_NOTE);
    }

    public static boolean isUnscoped(String note) {
        return !isEngagementPause(note) && !isAiGlp1Pause(note);
    }

    private static String text(String note) {
        return note == null ? "" : note;
    }
}
