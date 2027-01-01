package com.larkfield.gatekeeper.dto;

import java.util.List;
import java.util.Map;

// Ops read model: counts, recent decisions, kill switch, and AI/SMS breakdown.
public record OpsSummaryResponse(
        Map<String, Long> outcomes,
        List<RecentDecision> recentDecisions,
        RecentPage recentPage,
        KillSwitch killSwitch,
        ChannelBreakdown ai,
        ChannelBreakdown sms) {

    public record RecentDecision(
            String requestId,
            String memberId,
            String sourceSystem,
            String channel,
            String outcome,
            String reason,
            String decidedAt) {
    }

    public record RecentPage(int page, int pageSize, long total) {
    }

    public record KillSwitch(boolean paused) {
    }

    public record ChannelBreakdown(long volume, Map<String, Long> reasons) {
    }
}
