package com.larkfield.gatekeeper.controller;

import static com.larkfield.gatekeeper.constant.GatekeeperConstants.NOT_FOUND;
import static com.larkfield.gatekeeper.constant.GatekeeperConstants.NOT_FOUND_MESSAGE;

import com.larkfield.gatekeeper.dto.ApiError;
import com.larkfield.gatekeeper.dto.ApiResponse;
import com.larkfield.gatekeeper.dto.DecisionRequest;
import com.larkfield.gatekeeper.dto.DecisionResponse;
import com.larkfield.gatekeeper.dto.ReplayRequest;
import com.larkfield.gatekeeper.mapper.DecisionMapper;
import com.larkfield.gatekeeper.service.DecisionService;
import com.larkfield.gatekeeper.service.ReplayService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

// HTTP door for outreach decisions; maps DTOs and wraps the shared envelope.
@RestController
public class DecisionController {

    private final DecisionService decisionService;
    private final DecisionMapper decisionMapper;
    private final ReplayService replayService;

    public DecisionController(
            DecisionService decisionService, DecisionMapper decisionMapper, ReplayService replayService) {
        this.decisionService = decisionService;
        this.decisionMapper = decisionMapper;
        this.replayService = replayService;
    }

    @PostMapping("/v1/decisions")
    public ApiResponse<DecisionResponse> decide(@RequestBody DecisionRequest request) {
        DecisionResponse response = decisionMapper.toResponse(
                decisionService.decide(decisionMapper.toEntity(request)));
        return ApiResponse.ok(response);
    }

    @PostMapping("/v1/replay")
    public ApiResponse<Void> replay(@RequestBody ReplayRequest request) throws Exception {
        replayService.replay(request.requestsPath());
        return ApiResponse.ok(null);
    }

    @PostMapping("/v1/checks")
    public ApiResponse<DecisionResponse> check(@RequestBody DecisionRequest request) {
        DecisionResponse response = decisionMapper.toResponse(
                decisionService.check(decisionMapper.toEntity(request)));
        return ApiResponse.ok(response);
    }

    @GetMapping("/v1/decisions/{requestId}")
    public ResponseEntity<ApiResponse<DecisionResponse>> getDecision(@PathVariable String requestId) {
        return decisionService.findRecorded(requestId)
                .map(decisionMapper::toResponse)
                .map(response -> ResponseEntity.ok(ApiResponse.ok(response)))
                .orElseGet(() -> {
                    ApiResponse<DecisionResponse> missing = new ApiResponse<>(
                            false,
                            null,
                            new ApiError(NOT_FOUND, NOT_FOUND_MESSAGE));
                    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(missing);
                });
    }
}
