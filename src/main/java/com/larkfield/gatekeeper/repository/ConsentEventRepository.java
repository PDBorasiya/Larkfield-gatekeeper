package com.larkfield.gatekeeper.repository;

import com.larkfield.gatekeeper.entity.ConsentEventEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsentEventRepository extends JpaRepository<ConsentEventEntity, Long> {

    // Last consent change for this member and channel at or before contact time.
    Optional<ConsentEventEntity> findFirstByMemberIdAndChannelAndOccurredAtLessThanEqualOrderByOccurredAtDescIdDesc(
            String memberId, String channel, String occurredAt);
}
