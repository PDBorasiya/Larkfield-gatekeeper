package com.larkfield.gatekeeper.mapper;

import com.larkfield.gatekeeper.dto.DecisionRequest;
import com.larkfield.gatekeeper.dto.DecisionResponse;
import com.larkfield.gatekeeper.entity.DecisionEntity;
import org.springframework.stereotype.Component;

// Keeps API DTOs separate from the persisted decision row.
@Component
public class DecisionMapper {

    public DecisionEntity toEntity(DecisionRequest request) {
        DecisionEntity entity = new DecisionEntity();
        entity.setRequestId(request.requestId());
        entity.setMemberId(request.memberId());
        entity.setSourceSystem(request.sourceSystem());
        entity.setChannel(request.channel());
        entity.setCategory(request.category());
        entity.setRequestedAt(request.requestedAt());
        entity.setSendAt(request.sendAt());
        entity.setTemplateId(request.templateId());
        entity.setOverrideRequestedBy(request.overrideRequestedBy());
        return entity;
    }

    public DecisionResponse toResponse(DecisionEntity entity) {
        return new DecisionResponse(
                entity.getRequestId(),
                entity.getOutcome(),
                entity.getReason(),
                entity.getDecidedAt(),
                entity.getRetryAfter());
    }
}
