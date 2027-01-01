package com.larkfield.gatekeeper.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// End-of-window member snapshot loaded from members.csv.
@Entity
@Table(name = "members")
@Getter
@Setter
@NoArgsConstructor
public class MemberEntity {

    @Id
    @Column(name = "member_id")
    private String memberId;

    @Column(name = "client_id", nullable = false)
    private String clientId;

    @Column(nullable = false)
    private String program;

    @Column(name = "enrolled_at", nullable = false)
    private String enrolledAt;

    @Column(nullable = false)
    private String status;

    @Column(name = "status_changed_at")
    private String statusChangedAt;

    private String timezone;

    @Column(name = "device_os")
    private String deviceOs;
}
