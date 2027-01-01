package com.larkfield.gatekeeper.repository;

import com.larkfield.gatekeeper.entity.DecisionEntity;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DecisionRepository extends JpaRepository<DecisionEntity, String> {

    // Counts ALLOW sends for this member and source inside a rolling window.
    long countByMemberIdAndSourceSystemAndOutcomeAndDecidedAtGreaterThanAndDecidedAtLessThanEqual(
            String memberId, String sourceSystem, String outcome, String windowStart, String contactAt);

    // Oldest ALLOW first so the daily-cap retry can wait for the clearing send.
    List<DecisionEntity>
            findByMemberIdAndSourceSystemAndOutcomeAndDecidedAtGreaterThanAndDecidedAtLessThanEqualOrderByDecidedAtAsc(
                    String memberId, String sourceSystem, String outcome, String windowStart, String contactAt);

    // Counts ALLOW sends in a category so the marketing guarantee can see prior marketing.
    long countByMemberIdAndCategoryAndOutcomeAndDecidedAtGreaterThanAndDecidedAtLessThanEqual(
            String memberId, String category, String outcome, String windowStart, String contactAt);

    long countByOutcome(String outcome);

    // Newest first so Ops can page the latest recorded decisions.
    List<DecisionEntity> findByOrderByDecidedAtDescRequestIdDesc(Pageable pageable);

    List<DecisionEntity> findBySourceSystem(String sourceSystem);

    List<DecisionEntity> findByChannel(String channel);
}
