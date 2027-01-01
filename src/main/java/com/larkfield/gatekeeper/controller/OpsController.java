package com.larkfield.gatekeeper.controller;

import com.larkfield.gatekeeper.dto.ApiResponse;
import com.larkfield.gatekeeper.dto.ControlRequest;
import com.larkfield.gatekeeper.dto.OpsSummaryResponse;
import com.larkfield.gatekeeper.dto.OpsSummaryResponse.KillSwitch;
import com.larkfield.gatekeeper.service.OpsService;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// Ops HTTP: summary for the page, and live pause/resume for the kill switch.
@RestController
public class OpsController {

    private final OpsService opsService;

    public OpsController(OpsService opsService) {
        this.opsService = opsService;
    }

    // Serve the Ops page at / so callers get HTML, not a welcome-page forward.
    @GetMapping(value = "/", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<Resource> opsPage() {
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_HTML)
                .body(new ClassPathResource("static/index.html"));
    }

    @GetMapping("/v1/ops")
    public ApiResponse<OpsSummaryResponse> summary(@RequestParam(defaultValue = "1") int page) {
        return ApiResponse.ok(opsService.summary(page));
    }

    @PostMapping("/v1/ops/control")
    public ApiResponse<KillSwitch> control(@RequestBody ControlRequest request) {
        return ApiResponse.ok(opsService.applyControl(request));
    }
}
