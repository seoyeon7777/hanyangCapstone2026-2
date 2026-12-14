package com.capstone.fit.config;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 추천 피드(C 파트) 숫자 모음. 파이썬 recommend/rec_config.py와 같은 값이다.
 * 숫자를 바꿀 때는 여기만 바꾼다 (코드 안에 숫자를 두지 않는다).
 */
public final class RecConfig {

    private RecConfig() {
    }

    // ── 최종 점수 비중 (합 1.0) ──
    public static final double W_BODY = 0.60;   // 체형 적합도 (B 파트 매칭 점수)
    public static final double W_PREF = 0.25;   // 취향 점수 (클릭·찜·구매 학습)
    public static final double W_TREND = 0.15;  // 시즌·인기 점수

    public static final double W_SEASON = 0.5;
    public static final double W_POPULARITY = 0.5;
    public static final double PREF_DEFAULT = 0.5;

    public static final double SINGLE_TYPE_GAP = 0.10;  // 1·2위 격차가 이 이상이면 단일형

    public static final List<String> TYPES = List.of("S", "W", "N");
    public static final Map<String, String> TYPE_NAMES = Map.of("S", "스트레이트", "W", "웨이브", "N", "내추럴");
    public static final List<String> SEASONS = List.of("spring", "summer", "fall", "winter");
    public static final Map<String, String> SEASON_NAMES = Map.of(
            "spring", "봄", "summer", "여름", "fall", "가을", "winter", "겨울");

    // ── 정렬·다양성 ──
    public static final int TOP_N = 10;                 // "오늘의 추천" 개수
    public static final int MAX_SAME_CATEGORY_RUN = 2;  // 같은 종류 연속 최대 개수
    public static final int MAX_SAME_REP_TAG = 3;       // 한 묶음 안에서 같은 대표 태그 최대 개수
    public static final int CATEGORY_TOP_N = 4;         // 카테고리 섹션마다 보여 줄 개수

    /** 섹션 순서 = 이 순서 */
    public static final Map<String, String> CATEGORY_TITLES;

    static {
        Map<String, String> titles = new LinkedHashMap<>();
        titles.put("top", "상의");
        titles.put("bottom", "하의");
        titles.put("outer", "아우터");
        titles.put("dress", "원피스");
        CATEGORY_TITLES = Map.copyOf(titles);
    }

    /** 섹션 순서를 지킨 카테고리 목록 */
    public static final List<String> CATEGORY_ORDER = List.of("top", "bottom", "outer", "dress");

    /** 옷 종류 → 묶음 (바지·치마는 하의 하나) */
    public static final Map<String, String> OUTFIT_GROUP = Map.of(
            "top", "top", "outer", "outer", "bottom", "bottom",
            "pants", "bottom", "skirt", "bottom", "dress", "dress");

    public static final int OUTFIT_TOP_N = 3;  // "추천 코디" 세트 수

    // ── 추천 이유 ──
    public static final int REASON_MAX_TAGS = 2;
    public static final String REASON_FALLBACK = "지금 계절과 인기를 반영한 추천이에요.";
    public static final String REASON_EXCLUDED = "체형에 맞지 않는 디자인이 있어 추천에서 뺐어요.";

    // ── 피드백 학습 ──
    public static final Map<String, Double> EVENT_WEIGHTS;

    static {
        Map<String, Double> w = new LinkedHashMap<>();
        w.put("click", 0.05);
        w.put("like", 0.10);
        w.put("purchase", 0.20);
        w.put("return", -0.20);
        EVENT_WEIGHTS = java.util.Collections.unmodifiableMap(w);
    }

    public static final Set<String> POSITIVE_EVENTS = Set.of("like", "purchase");
    public static final int PREF_WINDOW = 50;        // 취향은 최근 반응 50개로만 계산
    public static final String UNLIKE_EVENT = "unlike";

    // ── 체형 재진단 안내 ──
    public static final int REDIAG_WINDOW = 20;
    public static final double REDIAG_RATIO = 0.5;
    public static final int REDIAG_MIN_EVENTS = 10;
    public static final String REDIAG_MESSAGE = "최근 고른 옷이 진단 결과와 많이 달라요. 체형을 다시 진단해 볼까요?";

    // ── 무한 스크롤 ──
    public static final int SCROLL_PAGE_SIZE = 10;
    public static final int SCROLL_MAX_PAGE_SIZE = 50;
    public static final int SCROLL_MAX_SHOWN = 5000;

    // ── 홈 토글 ──
    public static final List<String> MODES = List.of("body", "general");  // body = 골격 맞춤(ON), general = 일반(OFF)
    public static final double GENERAL_W_POPULARITY = 0.5;
    public static final double GENERAL_W_PREF = 0.3;
    public static final double GENERAL_W_SEASON = 0.2;
    public static final double GENERAL_PREF_MIN = 0.65;
    public static final double GENERAL_POPULAR_MIN = 0.75;
    public static final String GENERAL_REASON_PREF = "자주 본 스타일과 비슷해요";
    public static final String GENERAL_REASON_POPULAR = "요즘 많이 찾는 인기 상품이에요";
    public static final String GENERAL_REASON_SEASON = "지금 계절에 입기 좋아요";

    /** 월 → 계절 */
    public static String seasonOfMonth(int month) {
        return switch (month) {
            case 12, 1, 2 -> "winter";
            case 3, 4, 5 -> "spring";
            case 6, 7, 8 -> "summer";
            default -> "fall";
        };
    }
}
