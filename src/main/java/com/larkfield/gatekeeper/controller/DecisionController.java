package com.larkfield.gatekeeper.controller;

import com.larkfield.gatekeeper.dto.ApiResponse;
import com.larkfield.gatekeeper.dto.DecisionRequest;
import com.larkfield.gatekeeper.dto.DecisionResponse;
import com.larkfield.gatekeeper.mapper.DecisionMapper;
import com.larkfield.gatekeeper.service.DecisionService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

// HTTP door for outreach decisions; maps DTOs and wraps the shared envelope.
@RestController
public class DecisionController {

    private final DecisionService decisionService;
    private final DecisionMapper decisionMapper;

    public DecisionController(DecisionService decisionService, DecisionMapper decisionMapper) {
        this.decisionService = decisionService;
        this.decisionMapper = decisionMapper;
    }

    @PostMapping("/v1/decisions")
    public ApiResponse<DecisionResponse> decide(@RequestBody DecisionRequest request) {
        DecisionResponse response = decisionMapper.toResponse(
                decisionService.decide(decisionMapper.toEntity(request)));
        return ApiResponse.ok(response);
    }
}
