package com.larkfield.gatekeeper.dto;

public record DecisionResponse(
        String requestId,
        String outcome,
        String reason,
        String decidedAt,
        String retryAfter) {
}
