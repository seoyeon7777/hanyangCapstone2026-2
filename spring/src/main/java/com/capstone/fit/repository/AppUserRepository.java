package com.capstone.fit.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.capstone.fit.domain.AppUser;

/** 추천 사용자 저장소 (Repository) */
public interface AppUserRepository extends JpaRepository<AppUser, String> {
}
