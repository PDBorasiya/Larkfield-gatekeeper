package com.larkfield.gatekeeper.service;

import com.larkfield.gatekeeper.entity.DecisionEntity;
import com.larkfield.gatekeeper.entity.MemberEntity;
import com.larkfield.gatekeeper.repository.DecisionRepository;
import com.larkfield.gatekeeper.repository.MemberRepository;
import org.springframework.stereotype.Service;

// Decides ALLOW/DENY and records the outcome for every outreach request.
@Service
public class DecisionService {

    private static final String ALLOW = "ALLOW";
    private static final String DENY = "DENY";
    private static final String ALLOWED_REASON = "allowed";
    private static final String TERMINATED = "terminated";
    private static final String DELETED = "deleted";

    private final DecisionRepository decisionRepository;
    private final MemberRepository memberRepository;

    public DecisionService(DecisionRepository decisionRepository, MemberRepository memberRepository) {
        this.decisionRepository = decisionRepository;
        this.memberRepository = memberRepository;
    }

    public DecisionEntity decide(DecisionEntity request) {
        MemberEntity member = memberRepository.findById(request.getMemberId()).orElse(null);
        // Snapshot status for now; as-of send_at comes in the enrollment/status step.
        if (member != null && isBlockedStatus(member.getStatus())) {
            request.setOutcome(DENY);
            request.setReason(member.getStatus());
        } else {
            request.setOutcome(ALLOW);
            request.setReason(ALLOWED_REASON);
        }
        // Contact time is send_at until retries exist.
        request.setDecidedAt(request.getSendAt());
        return decisionRepository.save(request);
    }

    private static boolean isBlockedStatus(String status) {
        return TERMINATED.equals(status) || DELETED.equals(status);
    }
}
