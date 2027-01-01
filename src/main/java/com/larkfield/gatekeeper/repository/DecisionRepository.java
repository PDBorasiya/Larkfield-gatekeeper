package com.larkfield.gatekeeper.repository;

import com.larkfield.gatekeeper.entity.DecisionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DecisionRepository extends JpaRepository<DecisionEntity, String> {
}
