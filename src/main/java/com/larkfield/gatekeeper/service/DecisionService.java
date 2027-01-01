package com.larkfield.gatekeeper.service;

import com.larkfield.gatekeeper.entity.ConsentEventEntity;
import com.larkfield.gatekeeper.entity.DecisionEntity;
import com.larkfield.gatekeeper.entity.MemberEntity;
import com.larkfield.gatekeeper.repository.ConsentEventRepository;
import com.larkfield.gatekeeper.repository.DecisionRepository;
import com.larkfield.gatekeeper.repository.MemberRepository;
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

    private final DecisionRepository decisionRepository;
    private final MemberRepository memberRepository;
    private final ConsentEventRepository consentEventRepository;

    public DecisionService(
            DecisionRepository decisionRepository,
            MemberRepository memberRepository,
            ConsentEventRepository consentEventRepository) {
        this.decisionRepository = decisionRepository;
        this.memberRepository = memberRepository;
        this.consentEventRepository = consentEventRepository;
    }

    public DecisionEntity decide(DecisionEntity request) {
        Optional<DecisionEntity> existing = decisionRepository.findById(request.getRequestId());
        if (existing.isPresent()) {
            // Replay of the same request_id returns the stored decision.
            return existing.get();
        }
        MemberEntity member = memberRepository.findById(request.getMemberId()).orElse(null);
        String contactAt = request.getSendAt();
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
}
