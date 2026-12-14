package com.capstone.fit.controller;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.capstone.fit.config.RecConfig;
import com.capstone.fit.domain.Body;
import com.capstone.fit.domain.Product;
import com.capstone.fit.domain.Scored;
import com.capstone.fit.service.DiagnosisService;
import com.capstone.fit.service.FeedService;
import com.capstone.fit.service.ProductCatalog;
import com.capstone.fit.service.RecommendService;

/**
 * 추천 REST API (Controller). 파이썬 recommend/feed_api.py와 같은 주소·요청·응답 모양이라
 * 안드로이드 앱도 서버 주소만 바꾸면 그대로 쓸 수 있다.
 *
 * GET/POST /api/feed          홈 섹션 (오늘의 추천·카테고리·추천 코디)
 * GET/POST /api/feed/scroll   무한 스크롤 (page·size·shown)
 * POST     /api/feed/event    반응 기록 (click·like·unlike·purchase·return)
 * POST     /api/diagnose      설문으로 체형 진단 (저장하지 않음)
 */
@RestController
@RequestMapping("/api")
public class FeedApiController {

    private final DiagnosisService diagnosis;
    private final FeedService feed;
    private final RecommendService store;
    private final ProductCatalog catalog;
    private final ScreenMapper screen;

    public FeedApiController(DiagnosisService diagnosis, FeedService feed, RecommendService store,
                             ProductCatalog catalog, ScreenMapper screen) {
        this.diagnosis = diagnosis;
        this.feed = feed;
        this.store = store;
        this.catalog = catalog;
        this.screen = screen;
    }

    /** 요청에서 꺼낸 값 (파이썬 resolve_request 결과) */
    record Resolved(Map<String, ?> data, RecommendService.UserState user, Body body, String season, String mode) {
    }

    // ───────────────────────── 엔드포인트 ─────────────────────────

    @GetMapping("/feed")
    public Map<String, Object> getFeed(@RequestParam Map<String, String> params) {
        return home(resolve(params, false));
    }

    @PostMapping("/feed")
    public Map<String, Object> postFeed(@RequestBody(required = false) Map<String, Object> body) {
        return home(resolve(body, true));
    }

    @GetMapping("/feed/scroll")
    public Map<String, Object> getScroll(@RequestParam Map<String, String> params) {
        return scroll(resolve(params, false));
    }

    @PostMapping("/feed/scroll")
    public Map<String, Object> postScroll(@RequestBody(required = false) Map<String, Object> body) {
        return scroll(resolve(body, true));
    }

    @PostMapping("/diagnose")
    public Map<String, Object> diagnose(@RequestBody(required = false) Map<String, Object> data) {
        data = data == null ? Map.of() : data;
        if (data.get("answers") == null) {
            throw new ApiException("answers가 필요합니다 ({\"version\": 2, \"q1\": 1, ..., \"q15\": 3}, 7~15문항)");
        }
        DiagnosisService.Diagnosis d = diagnosis.classify(answersArg(data));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("primary", d.primary());
        out.put("secondary", d.secondary());
        out.put("ratios", d.ratios());
        out.put("confidence", d.confidence());
        out.put("is_mixed", d.isMixed());
        out.put("used_measurements", false);   // 팀 결정: 카메라 치수는 진단에 쓰지 않는다
        out.put("notice", "");
        return out;
    }

    @PostMapping("/feed/event")
    public Map<String, Object> event(@RequestBody(required = false) Map<String, Object> data) {
        data = data == null ? Map.of() : data;
        if (!(data.get("user_id") instanceof String userId) || !(data.get("product_id") instanceof String productId)) {
            throw new ApiException("user_id와 product_id는 문자열이어야 합니다");
        }
        if (store.user(userId) == null) {
            throw new ApiException("먼저 /api/feed 또는 /api/feed/scroll을 user_id와 함께 불러 주십시오");
        }
        Product item = catalog.find(productId).orElseThrow(() -> new ApiException("없는 상품입니다"));
        String event = data.get("event") instanceof String s ? s : String.valueOf(data.get("event"));
        try {
            store.addEvent(userId, item, event);
        } catch (IllegalArgumentException e) {
            throw new ApiException(e.getMessage());
        }
        RecommendService.UserState user = store.user(userId);
        // 지금 체형으로 진단된 뒤의 반응만 본다 (다시 진단하면 예전 찜으로 안내가 뜨지 않게)
        boolean rediag = feed.needRediagnosis(user.historySinceBody(), user.body());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("pref", user.pref());
        out.put("need_rediagnosis", rediag);
        out.put("message", rediag ? RecConfig.REDIAG_MESSAGE : "");
        return out;
    }

    // ───────────────────────── 응답 만들기 ─────────────────────────

    private Map<String, Object> home(Resolved req) {
        Map<String, Double> pref = req.user() == null ? null : req.user().pref();
        List<Map<String, Object>> sections = new ArrayList<>();
        for (FeedService.Section s : feed.homeFeed(req.body(), catalog.all(), pref, req.season(), req.mode())) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("title", s.title());
            m.put("items", s.outfits() != null ? s.outfits().stream().map(screen::outfit).toList()
                    : screen.items(s.items()));
            sections.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("mode", req.mode());
        out.put("body", req.body());
        out.put("season", req.season());
        out.put("sections", sections);
        return out;
    }

    private Map<String, Object> scroll(Resolved req) {
        int page = intArg(req.data(), "page", 0, 0, 10_000);
        int size = intArg(req.data(), "size", RecConfig.SCROLL_PAGE_SIZE, 1, RecConfig.SCROLL_MAX_PAGE_SIZE);
        List<String> shown = shownArg(req.data());
        Map<String, Double> pref = req.user() == null ? null : req.user().pref();

        // 다양성 규칙의 묶음은 항상 10개다. size는 "몇 개를 보낼지"만 정한다
        List<Scored> scored = feed.scoreByMode(req.mode(), req.body(), catalog.all(), pref, req.season());
        List<Scored> ordered;
        int start;
        if (shown == null) {
            ordered = feed.feedOrder(scored, List.of());
            start = page * size;
        } else {
            // 이미 보여 준 옷은 그 순서로 고정하고 그 뒤를 잇는다 (스크롤 도중 취향이 바뀌어도 겹침·빠짐 없음)
            ordered = feed.feedOrder(scored, shown);
            Set<String> ids = new HashSet<>();
            ordered.forEach(r -> ids.add(r.id()));
            start = (int) new HashSet<>(shown).stream().filter(ids::contains).count();
        }
        List<Scored> chunk = ordered.subList(Math.min(start, ordered.size()), Math.min(start + size, ordered.size()));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("mode", req.mode());
        out.put("body", req.body());
        out.put("season", req.season());
        out.put("page", page);
        out.put("size", size);
        out.put("total", ordered.size());
        out.put("has_more", start + size < ordered.size());
        out.put("items", screen.items(chunk));
        return out;
    }

    // ───────────────────────── 요청 읽기 ─────────────────────────

    /**
     * 체형은 셋 중 하나로 받는다: answers(설문 → 진단) / profile(A 결과) / body.ratio(비율).
     * user_id가 있으면 사용자를 만들거나 불러오고, 비율을 안 보내면 저장된 체형을 쓴다.
     * mode=general(토글 OFF)이면 체형이 없어도 된다.
     */
    Resolved resolve(Map<String, ?> data, boolean post) {
        data = data == null ? Map.of() : data;
        Body body = null;
        String answersJson = null;
        Map<String, ?> ratio = null;
        try {
            if (post) {
                Object bodyIn = data.get("body");
                if (bodyIn != null && !(bodyIn instanceof Map)) {
                    throw new ApiException("body는 {\"ratio\": {\"S\": .., \"W\": .., \"N\": ..}} 모양이어야 합니다");
                }
                if (bodyIn instanceof Map<?, ?> b && b.get("ratio") != null) {
                    if (!(b.get("ratio") instanceof Map<?, ?> r)) {
                        throw new ApiException("ratio는 S, W, N 숫자여야 합니다");
                    }
                    ratio = castMap(r);
                }
                if (data.get("answers") != null) {
                    Map<String, ?> answers = answersArg(data);
                    body = diagnosis.classify(answers).toBody();
                    answersJson = store.answersJson(answers);
                } else if (data.get("profile") != null) {
                    if (!(data.get("profile") instanceof Map<?, ?> profile) || !(profile.get("ratios") instanceof Map<?, ?> rs)
                            || !profile.containsKey("is_mixed")) {
                        throw new ApiException("profile은 A 파트 classify() 결과 모양이어야 합니다 (ratios, is_mixed)");
                    }
                    if (!(profile.get("is_mixed") instanceof Boolean mixed)) {
                        throw new ApiException("profile.is_mixed는 true 또는 false여야 합니다");
                    }
                    Body b = DiagnosisService.bodyFromRatio(castMap(rs));
                    body = new Body(b.ratio(), mixed ? "mixed" : "single", b.primary());
                }
            } else if (data.containsKey("S") || data.containsKey("W") || data.containsKey("N")) {
                ratio = data;   // 빠진 값은 0 (POST와 같게)
            }
            if (body == null && ratio != null) {
                body = DiagnosisService.bodyFromRatio(ratio);
            }
        } catch (DiagnosisService.InputException e) {
            throw new ApiException(e.getMessage());
        }

        Object uid = data.get("user_id");
        if (uid != null && !(uid instanceof String)) {
            throw new ApiException("user_id는 문자열이어야 합니다");
        }
        String userId = (String) uid;
        if (userId != null && (userId.isBlank() || userId.length() > 64)) {
            throw new ApiException("user_id는 1~64자 문자열이어야 합니다");
        }
        RecommendService.UserState user = userId == null ? null : store.user(userId);

        Object modeRaw = data.get("mode");
        String mode = modeRaw == null || "".equals(modeRaw) ? "body" : String.valueOf(modeRaw);
        if (!RecConfig.MODES.contains(mode)) {
            throw new ApiException("mode는 body, general 중 하나여야 합니다 (body = 토글 ON, general = 토글 OFF)");
        }

        boolean fromRequest = body != null;
        if (body == null && user != null && user.body() != null) {
            body = user.body();   // 이전에 보낸 체형 재사용
        } else if (body == null && "body".equals(mode)) {
            throw new ApiException("체형 비율(S, W, N)이 필요합니다 (체형 없이 보려면 mode=general)");
        }

        Object seasonRaw = data.get("season");
        String season = seasonRaw == null || "".equals(seasonRaw) ? currentSeason() : String.valueOf(seasonRaw);
        if (!RecConfig.SEASONS.contains(season)) {
            throw new ApiException("season은 spring, summer, fall, winter 중 하나여야 합니다");
        }

        if (userId != null) {
            if (user == null) {
                store.ensureUser(userId);
                user = new RecommendService.UserState(null, null, Map.of(), List.of(), List.of());
            }
            // 이번 요청에서 진단·입력한 체형이 저장된 것과 다를 때만 저장 (앱은 스크롤마다 같은 답을 보낸다)
            if (fromRequest && RecommendService.bodyChanged(user, body, answersJson)) {
                store.saveBody(userId, body, answersJson);
                user = new RecommendService.UserState(body, answersJson, user.pref(), user.history(), List.of());
            }
        }
        return new Resolved(data, user, body, season, mode);
    }

    public static String currentSeason() {
        return RecConfig.seasonOfMonth(LocalDate.now().getMonthValue());
    }

    private static Map<String, ?> answersArg(Map<String, ?> data) {
        if (!(data.get("answers") instanceof Map<?, ?> a)) {
            throw new ApiException("answers는 {\"version\": 2, \"q1\": 1, ..., \"q15\": 3} 모양이어야 합니다 (7~15문항)");
        }
        return castMap(a);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, ?> castMap(Map<?, ?> m) {
        for (Object k : m.keySet()) {
            if (!(k instanceof String)) {
                throw new ApiException("객체의 키는 문자열이어야 합니다");
            }
        }
        return (Map<String, ?>) m;
    }

    static int intArg(Map<String, ?> data, String name, int dflt, int low, int high) {
        Object raw = data.containsKey(name) ? data.get(name) : dflt;
        int value;
        if (raw instanceof Boolean) {
            throw new ApiException(name + "는 정수여야 합니다");
        } else if (raw instanceof Integer || raw instanceof Long || raw instanceof Short) {
            value = ((Number) raw).intValue();
        } else if (raw instanceof Number n) {
            if (n.doubleValue() != Math.rint(n.doubleValue())) {
                throw new ApiException(name + "는 정수여야 합니다");
            }
            value = n.intValue();
        } else {
            try {
                value = Integer.parseInt(String.valueOf(raw).trim());
            } catch (NumberFormatException e) {
                throw new ApiException(name + "는 정수여야 합니다");
            }
        }
        if (value < low || value > high) {
            throw new ApiException(name + "는 " + low + "~" + high + " 사이여야 합니다");
        }
        return value;
    }

    /** 이미 보여 준 product_id 목록 (선택). POST는 목록, GET은 쉼표로 이은 문자열. 없으면 null */
    static List<String> shownArg(Map<String, ?> data) {
        Object raw = data.get("shown");
        if (raw == null) {
            return null;
        }
        List<String> shown = new ArrayList<>();
        if (raw instanceof String s) {
            for (String part : s.split(",")) {
                if (!part.isEmpty()) {
                    shown.add(part);
                }
            }
        } else if (raw instanceof List<?> list) {
            for (Object o : list) {
                if (!(o instanceof String s)) {
                    throw new ApiException("shown은 product_id 문자열 목록이어야 합니다");
                }
                shown.add(s);
            }
        } else {
            throw new ApiException("shown은 product_id 문자열 목록이어야 합니다");
        }
        if (shown.size() > RecConfig.SCROLL_MAX_SHOWN) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "shown은 최대 " + RecConfig.SCROLL_MAX_SHOWN + "개까지 보낼 수 있습니다");
        }
        return shown;
    }
}
