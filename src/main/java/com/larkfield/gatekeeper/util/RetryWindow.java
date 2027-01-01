package com.larkfield.gatekeeper.util;

import static com.larkfield.gatekeeper.constant.GatekeeperConstants.DEFAULT_ZONE;
import static com.larkfield.gatekeeper.constant.GatekeeperConstants.WINDOW_END;
import static com.larkfield.gatekeeper.constant.GatekeeperConstants.WINDOW_START;

import com.larkfield.gatekeeper.entity.MemberEntity;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

// Places a daily-cap retry inside the member's assumed local 09:00-20:00 window.
public final class RetryWindow {

    private RetryWindow() {
    }

    public static ZoneId zoneOf(MemberEntity member) {
        if (member == null || member.getTimezone() == null || member.getTimezone().isBlank()) {
            return DEFAULT_ZONE;
        }
        return ZoneId.of(member.getTimezone());
    }

    public static String jitter(Instant releaseAt, ZoneId zone, String requestId) {
        ZonedDateTime local = releaseAt.atZone(zone);
        if (local.toLocalTime().isBefore(WINDOW_START)) {
            local = local.with(WINDOW_START);
        } else if (!local.toLocalTime().isBefore(WINDOW_END)) {
            local = local.plusDays(1).with(WINDOW_START);
        }
        long windowSeconds = Duration.between(local, local.with(WINDOW_END)).getSeconds();
        long jitterSeconds = Math.floorMod(requestId.hashCode(), windowSeconds);
        return local.plusSeconds(jitterSeconds).toInstant().toString();
    }
}
