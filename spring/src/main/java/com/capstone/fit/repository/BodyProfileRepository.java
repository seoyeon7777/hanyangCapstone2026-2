package com.capstone.fit.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.capstone.fit.domain.BodyProfile;

/** 체형 진단 기록 저장소 (Repository) */
public interface BodyProfileRepository extends JpaRepository<BodyProfile, Long> {

    /** 지금 체형 (가장 최근 current 행) */
    Optional<BodyProfile> findFirstByUser_IdAndCurrentTrueOrderByIdDesc(String userId);

    List<BodyProfile> findByUser_IdAndCurrentTrue(String userId);
}
