package com.larkfield.gatekeeper.service;

import com.larkfield.gatekeeper.entity.DecisionEntity;
import com.larkfield.gatekeeper.repository.DecisionRepository;
import org.springframework.stereotype.Service;

@Service
public class DecisionService {

    private static final String ALLOW = "ALLOW";
    private static final String ALLOWED_REASON = "allowed";

    private final DecisionRepository decisionRepository;

    public DecisionService(DecisionRepository decisionRepository) {
        this.decisionRepository = decisionRepository;
    }

    public DecisionEntity decide(DecisionEntity request) {
        request.setOutcome(ALLOW);
        request.setReason(ALLOWED_REASON);
        request.setDecidedAt(request.getSendAt());
        return decisionRepository.save(request);
    }
}
