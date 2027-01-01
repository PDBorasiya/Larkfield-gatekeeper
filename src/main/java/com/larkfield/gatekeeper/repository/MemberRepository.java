package com.larkfield.gatekeeper.repository;

import com.larkfield.gatekeeper.entity.MemberEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberRepository extends JpaRepository<MemberEntity, String> {
}
