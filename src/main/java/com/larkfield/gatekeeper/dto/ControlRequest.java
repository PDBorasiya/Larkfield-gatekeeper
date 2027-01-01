package com.larkfield.gatekeeper.dto;

// Ops pause or resume written onto the existing control-event log.
public record ControlRequest(String action, String actor, String note, String occurredAt) {
}
