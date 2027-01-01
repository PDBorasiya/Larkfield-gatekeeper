package com.larkfield.gatekeeper.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// One consent change loaded from consent_events.csv.
@Entity
@Table(name = "consent_events")
@Getter
@Setter
@NoArgsConstructor
public class ConsentEventEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private String memberId;

    @Column(nullable = false)
    private String channel;

    @Column(nullable = false)
    private String event;

    @Column(name = "occurred_at", nullable = false)
    private String occurredAt;

    private String source;
}
