package com.capstone.fit.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * 추천 사용자 (Model). 웹은 브라우저마다 "web-…" 아이디를 만들어 쓴다.
 * 안드로이드 앱이 보내는 "app-…" 아이디도 같은 API로 받을 수 있다.
 */
@Entity
@Table(name = "app_users")
public class AppUser {

    @Id
    @Column(length = 64)
    private String id;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    protected AppUser() {
    }

    public AppUser(String id) {
        this.id = id;
        this.createdAt = LocalDateTime.now();
    }

    public String getId() {
        return id;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
