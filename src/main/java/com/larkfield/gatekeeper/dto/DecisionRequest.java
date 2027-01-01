package com.larkfield.gatekeeper.dto;

public record DecisionRequest(
        String requestId,
        String memberId,
        String sourceSystem,
        String channel,
        String category,
        String requestedAt,
        String sendAt,
        String templateId,
        String overrideRequestedBy) {
}
