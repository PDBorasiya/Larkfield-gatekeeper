package com.larkfield.gatekeeper.service;

import com.larkfield.gatekeeper.entity.ConsentEventEntity;
import com.larkfield.gatekeeper.entity.ControlEventEntity;
import com.larkfield.gatekeeper.entity.DecisionEntity;
import com.larkfield.gatekeeper.entity.MemberEntity;
import com.larkfield.gatekeeper.repository.ConsentEventRepository;
import com.larkfield.gatekeeper.repository.ControlEventRepository;
import com.larkfield.gatekeeper.repository.DecisionRepository;
import com.larkfield.gatekeeper.repository.MemberRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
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
    private static final String OPTED_OUT = "opted_out";
    private static final String OPT_OUT_EVENT = "opt_out";
    private static final String OPT_IN_EVENT = "opt_in";
    private static final String NO_OPT_IN = "no_opt_in";
    private static final String EMAIL = "email";
    private static final String SMS = "sms";
    private static final String PUSH = "push";
    private static final String PAUSED = "paused";
    private static final String PAUSE_ACTION = "pause";
    private static final String ENGAGEMENT = "engagement";
    private static final String AI_ASSISTANT = "ai_assistant";
    private static final String GLP1 = "GLP1";
    private static final String ENGAGEMENT_PAUSE_NOTE = "engagement";
    private static final String AI_PAUSE_NOTE = "AI assistant";
    private static final String GLP1_PAUSE_NOTE = "GLP-1";
    private static final String DEFER = "DEFER";
    private static final String DAILY_CAP = "daily_cap";
    private static final String WEEKLY_CAP = "weekly_cap";
    private static final String CAMPAIGNS = "campaigns";
    private static final String COACH = "coach";
    private static final String CLINICAL = "clinical";
    private static final String TRANSACTIONAL = "transactional";
    private static final String MARKETING = "marketing";
    private static final String MARKETING_GUARANTEE = "marketing_guarantee";
    private static final String EXPIRED = "expired";
    private static final Duration DAILY_WINDOW = Duration.ofHours(24);
    private static final Duration WEEKLY_WINDOW = Duration.ofDays(7);
    private static final int CAMPAIGN_DAILY_CAP = 1;
    private static final int CAMPAIGN_WEEKLY_CAP = 3;
    private static final int AI_DAILY_CAP = 1;
    private static final int AI_WEEKLY_CAP = 3;
    private static final int COACH_DAILY_CAP = 2;
    private static final int COACH_WEEKLY_CAP = 5;
    private static final ZoneId DEFAULT_ZONE = ZoneId.of("America/New_York");
    private static final LocalTime WINDOW_START = LocalTime.of(9, 0);
    private static final LocalTime WINDOW_END = LocalTime.of(20, 0);

    private final DecisionRepository decisionRepository;
    private final MemberRepository memberRepository;
    private final ConsentEventRepository consentEventRepository;
    private final ControlEventRepository controlEventRepository;

    public DecisionService(
            DecisionRepository decisionRepository,
            MemberRepository memberRepository,
            ConsentEventRepository consentEventRepository,
            ControlEventRepository controlEventRepository) {
        this.decisionRepository = decisionRepository;
        this.memberRepository = memberRepository;
        this.consentEventRepository = consentEventRepository;
        this.controlEventRepository = controlEventRepository;
    }

    public DecisionEntity decide(DecisionEntity request) {
        Optional<DecisionEntity> existing = decisionRepository.findById(request.getRequestId());
        if (existing.isPresent()) {
            // Exact duplicates stay frozen; a later send_at retries a stored DEFER.
            return isDeferRetry(existing.get(), request)
                    ? retryDeferred(existing.get(), request.getSendAt())
                    : existing.get();
        }
        return recordDecision(request, request.getSendAt());
    }

    // Preview the same policy as decide without writing a row or burning a cap.
    public DecisionEntity check(DecisionEntity request) {
        Optional<DecisionEntity> existing = decisionRepository.findById(request.getRequestId());
        if (existing.isPresent()) {
            return existing.get();
        }
        applyContactRules(request, request.getSendAt());
        request.setDecidedAt(request.getSendAt());
        return request;
    }

    // Lookup only; missing ids stay missing so MCP cannot invent a decision.
    public Optional<DecisionEntity> findRecorded(String requestId) {
        return decisionRepository.findById(requestId);
    }

    private static boolean isDeferRetry(DecisionEntity stored, DecisionEntity request) {
        return DEFER.equals(stored.getOutcome())
                && Instant.parse(request.getSendAt()).isAfter(Instant.parse(stored.getDecidedAt()));
    }

    private DecisionEntity retryDeferred(DecisionEntity stored, String contactAt) {
        stored.setSendAt(contactAt);
        stored.setRetryAfter(null);
        return recordDecision(stored, contactAt);
    }

    private DecisionEntity recordDecision(DecisionEntity request, String contactAt) {
        applyContactRules(request, contactAt);
        // Contact time is the requested send_at or the retry time.
        request.setDecidedAt(contactAt);
        return decisionRepository.save(request);
    }

    // Policy order: enrollment/status, consent, kill switch, then expiry and frequency.
    private void applyContactRules(DecisionEntity request, String contactAt) {
        MemberEntity member = memberRepository.findById(request.getMemberId()).orElse(null);
        if (member != null && contactAt.compareTo(member.getEnrolledAt()) < 0) {
            request.setOutcome(DENY);
            request.setReason(NOT_ENROLLED);
        } else if (member != null && isBlockedAt(member, contactAt)) {
            request.setOutcome(DENY);
            request.setReason(member.getStatus());
        } else if (isOptedOutAt(request.getMemberId(), request.getChannel(), contactAt)) {
            // Channel opt-out is never contacted on that channel.
            request.setOutcome(DENY);
            request.setReason(OPTED_OUT);
        } else if (missingRequiredOptInAt(request.getMemberId(), request.getChannel(), contactAt)) {
            // Email, SMS, and push need a current opt-in as of send_at.
            request.setOutcome(DENY);
            request.setReason(NO_OPT_IN);
        } else if (isPausedAt(request, member, contactAt)) {
            // Scoped Ops pauses deny only the sends named in the control note.
            request.setOutcome(DENY);
            request.setReason(PAUSED);
        } else if (isExpiredAi(request, contactAt)) {
            // AI that is still unsent 7d after requested_at is dropped.
            request.setOutcome(DENY);
            request.setReason(EXPIRED);
        } else {
            applyFrequencyCaps(request, member, contactAt);
            applyMarketingGuarantee(request, contactAt);
        }
    }

    private static boolean isExpiredAi(DecisionEntity request, String contactAt) {
        if (!AI_ASSISTANT.equals(request.getSourceSystem())) {
            return false;
        }
        Instant expiresAt = Instant.parse(request.getRequestedAt()).plus(WEEKLY_WINDOW);
        return !Instant.parse(contactAt).isBefore(expiresAt);
    }

    // One marketing ALLOW per rolling 7d can bypass a campaign daily DEFER or weekly DENY.
    private void applyMarketingGuarantee(DecisionEntity request, String contactAt) {
        if (!MARKETING.equals(request.getCategory()) || ALLOW.equals(request.getOutcome())) {
            return;
        }
        if (countMarketingAllows(request, contactAt) > 0) {
            return;
        }
        request.setOutcome(ALLOW);
        request.setReason(MARKETING_GUARANTEE);
        request.setRetryAfter(null);
    }

    private long countMarketingAllows(DecisionEntity request, String contactAt) {
        String windowStart = Instant.parse(contactAt).minus(WEEKLY_WINDOW).toString();
        return decisionRepository
                .countByMemberIdAndCategoryAndOutcomeAndDecidedAtGreaterThanAndDecidedAtLessThanEqual(
                        request.getMemberId(), MARKETING, ALLOW, windowStart, contactAt);
    }

    // Clinical and transactional skip caps. Weekly DENY is checked before daily DEFER.
    private void applyFrequencyCaps(DecisionEntity request, MemberEntity member, String contactAt) {
        if (!isCapped(request)) {
            request.setOutcome(ALLOW);
            request.setReason(ALLOWED_REASON);
            return;
        }
        if (countAllows(request, contactAt, WEEKLY_WINDOW) >= weeklyCap(request.getSourceSystem())) {
            request.setOutcome(DENY);
            request.setReason(WEEKLY_CAP);
        } else if (countAllows(request, contactAt, DAILY_WINDOW) >= dailyCap(request.getSourceSystem())) {
            request.setOutcome(DEFER);
            request.setReason(DAILY_CAP);
            request.setRetryAfter(retryAfter(request, member, contactAt));
        } else {
            request.setOutcome(ALLOW);
            request.setReason(ALLOWED_REASON);
        }
    }

    // Retry after the daily cap can clear, then jitter into local 09:00-20:00.
    private String retryAfter(DecisionEntity request, MemberEntity member, String contactAt) {
        List<DecisionEntity> allows = dailyAllows(request, contactAt);
        int clearingIndex = allows.size() - dailyCap(request.getSourceSystem());
        Instant releaseAt = Instant.parse(allows.get(clearingIndex).getDecidedAt()).plus(DAILY_WINDOW);
        return jitterIntoLocalWindow(releaseAt, zoneOf(member), request.getRequestId());
    }

    private List<DecisionEntity> dailyAllows(DecisionEntity request, String contactAt) {
        String windowStart = Instant.parse(contactAt).minus(DAILY_WINDOW).toString();
        return decisionRepository
                .findByMemberIdAndSourceSystemAndOutcomeAndDecidedAtGreaterThanAndDecidedAtLessThanEqualOrderByDecidedAtAsc(
                        request.getMemberId(), request.getSourceSystem(), ALLOW, windowStart, contactAt);
    }

    private static ZoneId zoneOf(MemberEntity member) {
        if (member == null || member.getTimezone() == null || member.getTimezone().isBlank()) {
            return DEFAULT_ZONE;
        }
        return ZoneId.of(member.getTimezone());
    }

    private static String jitterIntoLocalWindow(Instant releaseAt, ZoneId zone, String requestId) {
        ZonedDateTime local = releaseAt.atZone(zone);
        if (local.toLocalTime().isBefore(WINDOW_START)) {
            local = local.with(WINDOW_START);
        } else if (!local.toLocalTime().isBefore(WINDOW_END)) {
            local = local.plusDays(1).with(WINDOW_START);
        }
        long windowSeconds = Duration.between(local, local.with(WINDOW_END)).getSeconds();
        long jitterSeconds = Math.floorMod(requestId.hashCode(), windowSeconds);
        return local.plusSeconds(jitterSeconds).toInstant().toString();
    }

    private static boolean isCapped(DecisionEntity request) {
        if (CLINICAL.equals(request.getCategory()) || TRANSACTIONAL.equals(request.getCategory())) {
            return false;
        }
        String source = request.getSourceSystem();
        return CAMPAIGNS.equals(source) || AI_ASSISTANT.equals(source) || COACH.equals(source);
    }

    private long countAllows(DecisionEntity request, String contactAt, Duration window) {
        String windowStart = Instant.parse(contactAt).minus(window).toString();
        return decisionRepository
                .countByMemberIdAndSourceSystemAndOutcomeAndDecidedAtGreaterThanAndDecidedAtLessThanEqual(
                        request.getMemberId(), request.getSourceSystem(), ALLOW, windowStart, contactAt);
    }

    private static int dailyCap(String source) {
        if (COACH.equals(source)) {
            return COACH_DAILY_CAP;
        }
        return AI_ASSISTANT.equals(source) ? AI_DAILY_CAP : CAMPAIGN_DAILY_CAP;
    }

    private static int weeklyCap(String source) {
        if (COACH.equals(source)) {
            return COACH_WEEKLY_CAP;
        }
        return AI_ASSISTANT.equals(source) ? AI_WEEKLY_CAP : CAMPAIGN_WEEKLY_CAP;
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

    // Consent is evaluated at send_at; a later opt-in does not rewrite an earlier send.
    private boolean isOptedOutAt(String memberId, String channel, String contactAt) {
        Optional<ConsentEventEntity> latest = latestConsentAt(memberId, channel, contactAt);
        return latest.isPresent() && OPT_OUT_EVENT.equals(latest.get().getEvent());
    }

    private boolean missingRequiredOptInAt(String memberId, String channel, String contactAt) {
        if (!requiresCurrentOptIn(channel)) {
            return false;
        }
        Optional<ConsentEventEntity> latest = latestConsentAt(memberId, channel, contactAt);
        return latest.isEmpty() || !OPT_IN_EVENT.equals(latest.get().getEvent());
    }

    private static boolean requiresCurrentOptIn(String channel) {
        return EMAIL.equals(channel) || SMS.equals(channel) || PUSH.equals(channel);
    }

    private Optional<ConsentEventEntity> latestConsentAt(String memberId, String channel, String contactAt) {
        return consentEventRepository
                .findFirstByMemberIdAndChannelAndOccurredAtLessThanEqualOrderByOccurredAtDescIdDesc(
                        memberId, channel, contactAt);
    }

    // Pause is evaluated at send_at; a later resume does not rewrite an earlier send.
    private boolean isPausedAt(DecisionEntity request, MemberEntity member, String contactAt) {
        Optional<ControlEventEntity> latest = controlEventRepository
                .findFirstByOccurredAtLessThanEqualOrderByOccurredAtDescIdDesc(contactAt);
        if (latest.isEmpty() || !PAUSE_ACTION.equals(latest.get().getAction())) {
            return false;
        }
        String note = latest.get().getNote() == null ? "" : latest.get().getNote();
        if (note.contains(ENGAGEMENT_PAUSE_NOTE)) {
            return ENGAGEMENT.equals(request.getCategory());
        }
        if (note.contains(AI_PAUSE_NOTE) && note.contains(GLP1_PAUSE_NOTE)) {
            return AI_ASSISTANT.equals(request.getSourceSystem())
                    && member != null
                    && GLP1.equals(member.getProgram());
        }
        // An unscoped pause is the global Ops kill switch.
        return true;
    }
}
