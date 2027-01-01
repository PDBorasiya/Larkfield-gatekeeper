package com.larkfield.gatekeeper.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// Stored decision plus the request snapshot used to explain it later.
@Entity
@Table(name = "decisions")
@Getter
@Setter
@NoArgsConstructor
public class DecisionEntity {

    @Id
    @Column(name = "request_id")
    private String requestId;

    @Column(name = "member_id", nullable = false)
    private String memberId;

    @Column(name = "source_system", nullable = false)
    private String sourceSystem;

    @Column(nullable = false)
    private String channel;

    @Column(nullable = false)
    private String category;

    @Column(name = "requested_at", nullable = false)
    private String requestedAt;

    @Column(name = "send_at", nullable = false)
    private String sendAt;

    @Column(name = "template_id", nullable = false)
    private String templateId;

    @Column(name = "override_requested_by")
    private String overrideRequestedBy;

    @Column(nullable = false)
    private String outcome;

    @Column(nullable = false)
    private String reason;

    @Column(name = "decided_at", nullable = false)
    private String decidedAt;

    @Column(name = "retry_after")
    private String retryAfter;
}
