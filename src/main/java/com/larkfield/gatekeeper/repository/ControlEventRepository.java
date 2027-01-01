package com.larkfield.gatekeeper.repository;

import com.larkfield.gatekeeper.entity.ControlEventEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ControlEventRepository extends JpaRepository<ControlEventEntity, Long> {

    // Last pause or resume at or before contact time.
    Optional<ControlEventEntity> findFirstByOccurredAtLessThanEqualOrderByOccurredAtDescIdDesc(String occurredAt);
}
