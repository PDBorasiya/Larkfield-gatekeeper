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
    private static final String NOT_ENROLLED = "not_enrolled";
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
        String contactAt = request.getSendAt();
        if (member != null && contactAt.compareTo(member.getEnrolledAt()) < 0) {
            request.setOutcome(DENY);
            request.setReason(NOT_ENROLLED);
        } else if (member != null && isBlockedAt(member, contactAt)) {
            request.setOutcome(DENY);
            request.setReason(member.getStatus());
        } else {
            request.setOutcome(ALLOW);
            request.setReason(ALLOWED_REASON);
        }
        // Contact time is send_at until retries exist.
        request.setDecidedAt(contactAt);
        return decisionRepository.save(request);
    }

    // members.csv is an end snapshot; a later termination/deletion does not block earlier sends.
    private static boolean isBlockedAt(MemberEntity member, String contactAt) {
        if (!isBlockedStatus(member.getStatus())) {
            return false;
        }
        String changedAt = member.getStatusChangedAt();
        return changedAt == null || contactAt.compareTo(changedAt) >= 0;
    }

    private static boolean isBlockedStatus(String status) {
        return TERMINATED.equals(status) || DELETED.equals(status);
    }
}
