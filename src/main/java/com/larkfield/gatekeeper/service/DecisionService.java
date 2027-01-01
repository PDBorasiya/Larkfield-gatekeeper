package com.larkfield.gatekeeper.service;

import com.larkfield.gatekeeper.entity.DecisionEntity;
import com.larkfield.gatekeeper.entity.MemberEntity;
import com.larkfield.gatekeeper.repository.DecisionRepository;
import com.larkfield.gatekeeper.repository.MemberRepository;
import org.springframework.stereotype.Service;

@Service
public class DecisionService {

    private static final String ALLOW = "ALLOW";
    private static final String DENY = "DENY";
    private static final String ALLOWED_REASON = "allowed";
    private static final String TERMINATED = "terminated";

    private final DecisionRepository decisionRepository;
    private final MemberRepository memberRepository;

    public DecisionService(DecisionRepository decisionRepository, MemberRepository memberRepository) {
        this.decisionRepository = decisionRepository;
        this.memberRepository = memberRepository;
    }

    public DecisionEntity decide(DecisionEntity request) {
        MemberEntity member = memberRepository.findById(request.getMemberId()).orElse(null);
        if (member != null && TERMINATED.equals(member.getStatus())) {
            request.setOutcome(DENY);
            request.setReason(TERMINATED);
        } else {
            request.setOutcome(ALLOW);
            request.setReason(ALLOWED_REASON);
        }
        request.setDecidedAt(request.getSendAt());
        return decisionRepository.save(request);
    }
}
