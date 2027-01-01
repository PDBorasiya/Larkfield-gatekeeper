package com.larkfield.gatekeeper.service;

import static com.larkfield.gatekeeper.constant.GatekeeperConstants.AI_ASSISTANT;
import static com.larkfield.gatekeeper.constant.GatekeeperConstants.ALLOW;
import static com.larkfield.gatekeeper.constant.GatekeeperConstants.DEFAULT_ACTOR;
import static com.larkfield.gatekeeper.constant.GatekeeperConstants.DEFER;
import static com.larkfield.gatekeeper.constant.GatekeeperConstants.DENY;
import static com.larkfield.gatekeeper.constant.GatekeeperConstants.PAUSE;
import static com.larkfield.gatekeeper.constant.GatekeeperConstants.RECENT_PAGE_SIZE;
import static com.larkfield.gatekeeper.constant.GatekeeperConstants.SMS;

import com.larkfield.gatekeeper.dto.ControlRequest;
import com.larkfield.gatekeeper.dto.OpsSummaryResponse;
import com.larkfield.gatekeeper.dto.OpsSummaryResponse.ChannelBreakdown;
import com.larkfield.gatekeeper.dto.OpsSummaryResponse.KillSwitch;
import com.larkfield.gatekeeper.dto.OpsSummaryResponse.RecentDecision;
import com.larkfield.gatekeeper.entity.ControlEventEntity;
import com.larkfield.gatekeeper.entity.DecisionEntity;
import com.larkfield.gatekeeper.repository.ControlEventRepository;
import com.larkfield.gatekeeper.repository.DecisionRepository;
import com.larkfield.gatekeeper.util.PauseScope;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

// Ops summary plus live pause/resume appended to the same control-event log.
@Service
public class OpsService {

    private final DecisionRepository decisionRepository;
    private final ControlEventRepository controlEventRepository;

    public OpsService(DecisionRepository decisionRepository, ControlEventRepository controlEventRepository) {
        this.decisionRepository = decisionRepository;
        this.controlEventRepository = controlEventRepository;
    }

    public OpsSummaryResponse summary(int page) {
        int currentPage = Math.max(page, 1);
        return new OpsSummaryResponse(
                outcomeCounts(),
                recentDecisions(currentPage),
                new OpsSummaryResponse.RecentPage(currentPage, RECENT_PAGE_SIZE, decisionRepository.count()),
                new KillSwitch(isGloballyPaused()),
                breakdown(decisionRepository.findBySourceSystem(AI_ASSISTANT)),
                breakdown(decisionRepository.findByChannel(SMS)));
    }

    // Live pause/resume is a new control event so later send_at values honor it.
    public KillSwitch applyControl(ControlRequest request) {
        ControlEventEntity event = new ControlEventEntity();
        event.setOccurredAt(occurredAt(request));
        event.setActor(actor(request));
        event.setAction(request.action());
        event.setNote(request.note());
        controlEventRepository.save(event);
        return new KillSwitch(isGloballyPaused());
    }

    private Map<String, Long> outcomeCounts() {
        Map<String, Long> outcomes = new LinkedHashMap<>();
        outcomes.put(ALLOW, decisionRepository.countByOutcome(ALLOW));
        outcomes.put(DENY, decisionRepository.countByOutcome(DENY));
        outcomes.put(DEFER, decisionRepository.countByOutcome(DEFER));
        return outcomes;
    }

    private List<RecentDecision> recentDecisions(int page) {
        return decisionRepository
                .findByOrderByDecidedAtDescRequestIdDesc(PageRequest.of(page - 1, RECENT_PAGE_SIZE))
                .stream()
                .map(this::toRecent)
                .toList();
    }

    private RecentDecision toRecent(DecisionEntity decision) {
        return new RecentDecision(
                decision.getRequestId(),
                decision.getMemberId(),
                decision.getSourceSystem(),
                decision.getChannel(),
                decision.getOutcome(),
                decision.getReason(),
                decision.getDecidedAt());
    }

    // Volume is ALLOW count; reasons include DENY and DEFER so Finance can see why.
    private static ChannelBreakdown breakdown(List<DecisionEntity> decisions) {
        Map<String, Long> reasons = new LinkedHashMap<>();
        long volume = 0;
        for (DecisionEntity decision : decisions) {
            reasons.merge(decision.getReason(), 1L, Long::sum);
            if (ALLOW.equals(decision.getOutcome())) {
                volume++;
            }
        }
        return new ChannelBreakdown(volume, reasons);
    }

    // Global kill switch is an unscoped pause; historical scoped pauses stay scoped.
    private boolean isGloballyPaused() {
        return controlEventRepository.findFirstByOrderByOccurredAtDescIdDesc()
                .filter(event -> PAUSE.equals(event.getAction()))
                .filter(event -> PauseScope.isUnscoped(event.getNote()))
                .isPresent();
    }

    private static String occurredAt(ControlRequest request) {
        if (request.occurredAt() == null || request.occurredAt().isBlank()) {
            return Instant.now().toString();
        }
        return request.occurredAt();
    }

    private static String actor(ControlRequest request) {
        if (request.actor() == null || request.actor().isBlank()) {
            return DEFAULT_ACTOR;
        }
        return request.actor();
    }
}
