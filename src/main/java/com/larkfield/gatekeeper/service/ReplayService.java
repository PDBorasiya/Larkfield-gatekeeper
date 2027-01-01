package com.larkfield.gatekeeper.service;

import static com.larkfield.gatekeeper.constant.GatekeeperConstants.DEFER;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.larkfield.gatekeeper.dto.DecisionRequest;
import com.larkfield.gatekeeper.entity.DecisionEntity;
import com.larkfield.gatekeeper.mapper.DecisionMapper;
import com.larkfield.gatekeeper.repository.DecisionRepository;
import java.io.BufferedReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

// Replays outreach_requests.jsonl in send_at order and retries stored DEFER rows.
@Service
public class ReplayService {

    private final DecisionService decisionService;
    private final DecisionMapper decisionMapper;
    private final DecisionRepository decisionRepository;
    private final ObjectMapper objectMapper;

    public ReplayService(
            DecisionService decisionService,
            DecisionMapper decisionMapper,
            DecisionRepository decisionRepository,
            ObjectMapper objectMapper) {
        this.decisionService = decisionService;
        this.decisionMapper = decisionMapper;
        this.decisionRepository = decisionRepository;
        this.objectMapper = objectMapper;
    }

    public void replay(String requestsPath) throws Exception {
        List<DecisionRequest> requests = readRequests(requestsPath);
        requests.sort(Comparator.comparing(DecisionRequest::sendAt).thenComparing(DecisionRequest::requestId));
        Set<String> requestIds = new LinkedHashSet<>();
        for (DecisionRequest request : requests) {
            decisionService.decide(decisionMapper.toEntity(request));
            requestIds.add(request.requestId());
        }
        retryDeferred(requestIds);
    }

    private List<DecisionRequest> readRequests(String requestsPath) throws Exception {
        List<DecisionRequest> requests = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(Path.of(requestsPath))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isBlank()) {
                    requests.add(objectMapper.readValue(line, DecisionRequest.class));
                }
            }
        }
        return requests;
    }

    private void retryDeferred(Set<String> requestIds) {
        boolean retried = true;
        while (retried) {
            retried = false;
            for (String requestId : requestIds) {
                DecisionEntity stored = decisionRepository.findById(requestId).orElse(null);
                if (stored != null && DEFER.equals(stored.getOutcome()) && stored.getRetryAfter() != null) {
                    stored.setSendAt(stored.getRetryAfter());
                    decisionService.decide(stored);
                    retried = true;
                }
            }
        }
    }
}
