package com.capstone.fit.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.capstone.fit.config.RecConfig;
import com.capstone.fit.domain.AppUser;
import com.capstone.fit.domain.Body;
import com.capstone.fit.domain.BodyProfile;
import com.capstone.fit.domain.Product;
import com.capstone.fit.domain.UserEvent;
import com.capstone.fit.repository.AppUserRepository;
import com.capstone.fit.repository.BodyProfileRepository;
import com.capstone.fit.repository.UserEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 사용자 체형·반응 저장 (파이썬 recommend/store.py의 역할).
 *
 * - 체형: 진단이 바뀔 때만 새 행 (같은 답을 다시 보내는 것은 재진단이 아니다)
 * - 반응: 쌓기만 한다. 같은 상품 찜은 한 번만, 찜 해제는 그 상품의 찜 기록을 지운다
 * - 취향(pref): 저장하지 않고 최근 반응 50개로 매번 다시 계산
 */
@Service
public class RecommendService {

    /** 사용자 상태 (파이썬 store.user() 결과) */
    public record UserState(Body body, String answersJson, Map<String, Double> pref,
                            List<FeedService.History> history, List<FeedService.History> historySinceBody) {
    }

    private final AppUserRepository users;
    private final BodyProfileRepository bodies;
    private final UserEventRepository events;
    private final ObjectMapper om = new ObjectMapper();

    public RecommendService(AppUserRepository users, BodyProfileRepository bodies, UserEventRepository events) {
        this.users = users;
        this.bodies = bodies;
        this.events = events;
    }

    /** 사용자가 없으면 null */
    @Transactional(readOnly = true)
    public UserState user(String userId) {
        if (userId == null || !users.existsById(userId)) {
            return null;
        }
        BodyProfile current = bodies.findFirstByUser_IdAndCurrentTrueOrderByIdDesc(userId).orElse(null);
        long since = current == null ? 0 : current.getSinceEventId();
        List<FeedService.History> history = new ArrayList<>();
        List<FeedService.History> sinceBody = new ArrayList<>();
        for (UserEvent e : events.findByUser_IdOrderByIdAsc(userId)) {
            FeedService.History h = new FeedService.History(e.getProduct(), e.getEvent());
            history.add(h);
            if (e.getId() > since) {
                sinceBody.add(h);
            }
        }
        return new UserState(current == null ? null : current.toBody(),
                current == null ? null : current.getAnswersJson(),
                FeedService.prefFromHistory(history), history, sinceBody);
    }

    @Transactional
    public AppUser ensureUser(String userId) {
        return users.findById(userId).orElseGet(() -> users.save(new AppUser(userId)));
    }

    /** 설문 답을 비교·저장하기 좋게 키 순서를 맞춘 JSON으로 */
    public String answersJson(Map<String, ?> answers) {
        if (answers == null) {
            return null;
        }
        try {
            return om.writeValueAsString(new TreeMap<>(answers));
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("설문 답을 저장할 수 없습니다", e);
        }
    }

    /** 저장된 체형과 이번 체형이 다른지 (같으면 다시 쓰지 않는다) */
    public static boolean bodyChanged(UserState user, Body body, String answersJson) {
        Body old = user == null ? null : user.body();
        if (old == null || !old.primary().equals(body.primary())) {
            return true;
        }
        for (String t : RecConfig.TYPES) {
            if (Math.abs(old.r(t) - body.r(t)) > 1e-9) {
                return true;
            }
        }
        return answersJson != null && !answersJson.equals(user.answersJson());
    }

    /** 새 진단 저장: 예전 체형은 current=false, 재진단 안내는 지금부터의 반응만 본다 */
    @Transactional
    public void saveBody(String userId, Body body, String answersJson) {
        AppUser user = ensureUser(userId);
        for (BodyProfile old : bodies.findByUser_IdAndCurrentTrue(userId)) {
            old.setCurrent(false);
        }
        long lastEvent = events.findTopByUser_IdOrderByIdDesc(userId).map(UserEvent::getId).orElse(0L);
        bodies.save(new BodyProfile(user, body, answersJson, lastEvent));
    }

    /** 반응 저장. 모르는 반응이면 IllegalArgumentException. 같은 상품 찜은 한 번만 */
    @Transactional
    public void addEvent(String userId, Product item, String event) {
        if (RecConfig.UNLIKE_EVENT.equals(event)) {
            events.deleteLikes(userId, item.getProductId());
            return;
        }
        FeedService.updatePref(Map.of(), item, event);   // 모르는 반응이면 저장 전에 오류
        AppUser user = ensureUser(userId);
        if ("like".equals(event) && events.existsByUser_IdAndProduct_ProductIdAndEvent(userId, item.getProductId(), "like")) {
            return;
        }
        events.save(new UserEvent(user, item, event));
    }

    /** 찜한 상품 id (최근 찜이 앞) */
    @Transactional(readOnly = true)
    public List<String> likedIds(String userId) {
        if (userId == null) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (UserEvent e : events.findByUser_IdOrderByIdAsc(userId)) {
            if ("like".equals(e.getEvent()) && !out.contains(e.getProduct().getProductId())) {
                out.add(0, e.getProduct().getProductId());
            }
        }
        return out;
    }
}
