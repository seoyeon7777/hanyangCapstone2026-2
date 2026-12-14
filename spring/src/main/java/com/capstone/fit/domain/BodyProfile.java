package com.capstone.fit.domain;

import java.time.LocalDateTime;
import java.util.Map;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * 사용자의 체형 진단 기록 (Model). 진단이 바뀔 때마다 새 행을 만들고, 이전 행은 current=false로 둔다.
 * sinceEventId: 이 진단 이전의 마지막 반응 번호. 재진단 안내는 이 번호보다 뒤의 반응만 본다.
 */
@Entity
@Table(name = "body_profiles")
public class BodyProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private AppUser user;

    private double ratioS;
    private double ratioW;
    private double ratioN;

    @Column(length = 1)
    private String primaryType;

    /** single | mixed */
    @Column(length = 8)
    private String kind;

    /** 설문 답 JSON (설문으로 진단한 경우만) */
    @Column(length = 1000)
    private String answersJson;

    private boolean current;

    private long sinceEventId;

    private LocalDateTime createdAt;

    protected BodyProfile() {
    }

    public BodyProfile(AppUser user, Body body, String answersJson, long sinceEventId) {
        this.user = user;
        this.ratioS = body.ratio().get("S");
        this.ratioW = body.ratio().get("W");
        this.ratioN = body.ratio().get("N");
        this.primaryType = body.primary();
        this.kind = body.kind();
        this.answersJson = answersJson;
        this.current = true;
        this.sinceEventId = sinceEventId;
        this.createdAt = LocalDateTime.now();
    }

    public Body toBody() {
        return new Body(Map.of("S", ratioS, "W", ratioW, "N", ratioN), kind, primaryType);
    }

    public Long getId() {
        return id;
    }

    public String getAnswersJson() {
        return answersJson;
    }

    public boolean isCurrent() {
        return current;
    }

    public void setCurrent(boolean current) {
        this.current = current;
    }

    public long getSinceEventId() {
        return sinceEventId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
