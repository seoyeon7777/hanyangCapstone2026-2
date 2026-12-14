package com.capstone.fit.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.capstone.fit.config.RecConfig;
import com.capstone.fit.domain.Body;
import com.capstone.fit.domain.Outfit;
import com.capstone.fit.domain.Product;
import com.capstone.fit.domain.Scored;
import com.capstone.fit.support.PyRound;

/**
 * C 파트: 추천 피드 계산 (파이썬 recommend/feed.py).
 *
 * 최종 점수 = 체형 적합도 0.60 + 취향 0.25 + 계절·인기 0.15
 * 정렬할 때는 같은 종류 3연속을 막고, 10개 묶음 안에서 같은 대표 태그를 3개까지만 둔다.
 * DB를 쓰지 않는 계산만 모았다 (저장은 RecommendService).
 */
@Service
public class FeedService {

    /** 홈 섹션 하나. 추천 코디 섹션은 outfits, 나머지는 items를 쓴다 */
    public record Section(String title, List<Scored> items, List<Outfit> outfits) {
    }

    /** 반응 기록 한 줄 (오래된 것 → 최근 순) */
    public record History(Product item, String event) {
    }

    private final MatchingService matching;

    public FeedService(MatchingService matching) {
        this.matching = matching;
    }

    // ───────────────────────── 점수 ─────────────────────────

    /** 취향 점수 0~1: 상품 태그 중 pref에 있는 값의 평균을 0.5 + 평균/2로. 기록이 없으면 0.5 */
    public static double prefScore(Map<String, Double> pref, List<String> tags) {
        if (pref == null || pref.isEmpty()) {
            return RecConfig.PREF_DEFAULT;
        }
        double sum = 0;
        int n = 0;
        for (String t : tags) {
            Double v = pref.get(t);
            if (v != null) {
                sum += v;
                n++;
            }
        }
        if (n == 0) {
            return RecConfig.PREF_DEFAULT;
        }
        double avg = sum / n;
        return Math.min(1.0, Math.max(0.0, 0.5 + avg / 2));
    }

    /** 계절·인기 점수: 지금 계절이면 0.5 + 인기도 × 0.5 */
    public static double trendScore(Product item, String season) {
        double seasonMatch = item.getSeasons().contains(season) ? 1.0 : 0.0;
        return RecConfig.W_SEASON * seasonMatch + RecConfig.W_POPULARITY * item.getPopularity();
    }

    /** 토글 ON: 골격 맞춤 최종 점수 */
    public Scored finalScore(Body body, Product item, Map<String, Double> pref, String season) {
        MatchingService.Match m = matching.matchScore(body, item);
        double b = m.score();
        double p = prefScore(pref, item.getTags());
        double t = trendScore(item, season);
        double score = m.excluded() ? 0.0 : RecConfig.W_BODY * b + RecConfig.W_PREF * p + RecConfig.W_TREND * t;
        return new Scored(item, PyRound.round(score, 4), PyRound.round(b, 4), PyRound.round(p, 4),
                PyRound.round(t, 4), m.excluded(), m.goodTags(), m.avoidTags(), m.reasons());
    }

    /** 토글 OFF: 일반 쇼핑몰 점수 = 인기 0.5 + 취향 0.3 + 계절 0.2 (체형은 보지 않는다) */
    public Scored generalScore(Product item, Map<String, Double> pref, String season) {
        double pop = item.getPopularity();
        double p = prefScore(pref, item.getTags());
        double inSeason = item.getSeasons().contains(season) ? 1.0 : 0.0;
        double score = RecConfig.GENERAL_W_POPULARITY * pop + RecConfig.GENERAL_W_PREF * p
                + RecConfig.GENERAL_W_SEASON * inSeason;
        List<String> reasons = new ArrayList<>();
        if (p >= RecConfig.GENERAL_PREF_MIN) {
            reasons.add(RecConfig.GENERAL_REASON_PREF);
        }
        if (pop >= RecConfig.GENERAL_POPULAR_MIN) {
            reasons.add(RecConfig.GENERAL_REASON_POPULAR);
        }
        if (inSeason > 0) {
            reasons.add(RecConfig.GENERAL_REASON_SEASON);
        }
        return new Scored(item, PyRound.round(score, 4), null, PyRound.round(p, 4),
                PyRound.round(RecConfig.W_SEASON * inSeason + RecConfig.W_POPULARITY * pop, 4),
                false, List.of(), List.of(), reasons);
    }

    /** 토글 상태에 맞는 점수 목록. mode: body(ON) | general(OFF) */
    public List<Scored> scoreByMode(String mode, Body body, Collection<Product> items, Map<String, Double> pref,
                                    String season) {
        if (!RecConfig.MODES.contains(mode)) {
            throw new IllegalArgumentException("mode는 body, general 중 하나여야 합니다");
        }
        List<Scored> out = new ArrayList<>(items.size());
        for (Product item : items) {
            out.add("general".equals(mode) ? generalScore(item, pref, season) : finalScore(body, item, pref, season));
        }
        return out;
    }

    // ───────────────────────── 정렬 + 다양성 ─────────────────────────

    /** 제외된 옷을 빼고 점수 내림차순, 같으면 id 오름차순 */
    static List<Scored> byScore(List<Scored> scored) {
        List<Scored> kept = new ArrayList<>(scored.stream().filter(r -> !r.excluded()).toList());
        kept.sort(Comparator.comparingDouble((Scored r) -> -r.score()).thenComparing(Scored::id));
        return kept;
    }

    /** 대표 태그 = good_tags 첫 번째 (없으면 개수 제한 없음) */
    private static String repTag(Scored r) {
        return r.goodTags().isEmpty() ? null : r.goodTags().get(0);
    }

    private static String group(Scored r) {
        return RecConfig.OUTFIT_GROUP.get(r.clothingType());
    }

    /**
     * rank·feedOrder 공통: 다양성 규칙을 지키며 점수 높은 옷부터 하나씩 고른다.
     *
     * @param limit 최대 몇 개를 고를지 (null이면 끝까지)
     * @param block 대표 태그 개수를 세는 묶음 크기
     * @param shown 이미 화면에 보여 준 id 순서. 이 옷들은 그 순서 그대로 맨 앞에 둔다
     */
    static List<Scored> pickInOrder(List<Scored> scored, Integer limit, int block, List<String> shown) {
        List<Scored> candidates = byScore(scored);
        Map<String, Scored> byId = new HashMap<>();
        for (Scored r : candidates) {
            byId.put(r.id(), r);
        }
        List<Scored> result = new ArrayList<>();
        for (String pid : new LinkedHashSet<>(shown)) {
            Scored r = byId.get(pid);
            if (r != null) {
                result.add(r);
            }
        }
        Set<String> fixed = new HashSet<>();
        result.forEach(r -> fixed.add(r.id()));
        candidates.removeIf(r -> fixed.contains(r.id()));

        Map<String, Integer> tagCount = new HashMap<>();
        for (Scored r : result.subList(result.size() - result.size() % block, result.size())) {
            String tag = repTag(r);
            if (tag != null) {
                tagCount.merge(tag, 1, Integer::sum);
            }
        }

        while (!candidates.isEmpty() && (limit == null || result.size() < limit)) {
            if (!result.isEmpty() && result.size() % block == 0) {
                tagCount = new HashMap<>();   // 새 묶음 시작
            }
            Integer firstTagOk = null;
            Integer pickIndex = null;
            for (int i = 0; i < candidates.size(); i++) {
                Scored r = candidates.get(i);
                if (!tagOk(r, tagCount)) {
                    continue;
                }
                if (firstTagOk == null) {
                    firstTagOk = i;
                }
                if (categoryOk(r, result)) {
                    pickIndex = i;
                    break;
                }
            }
            if (pickIndex == null && firstTagOk != null) {
                pickIndex = firstTagOk;   // 두 규칙을 모두 지키는 옷이 없으면 종류 규칙만 포기
            }
            if (pickIndex == null) {
                if (limit != null && block >= limit) {
                    break;   // rank: 남은 옷이 모두 대표 태그 제한에 걸림
                }
                pickIndex = 0;   // 스크롤: 미룰 곳이 없으면 그냥 보여 준다
                for (int i = 0; i < candidates.size(); i++) {
                    if (categoryOk(candidates.get(i), result)) {
                        pickIndex = i;
                        break;
                    }
                }
            }
            Scored pick = candidates.remove((int) pickIndex);
            result.add(pick);
            String tag = repTag(pick);
            if (tag != null) {
                tagCount.merge(tag, 1, Integer::sum);
            }
        }
        return result;
    }

    private static boolean tagOk(Scored r, Map<String, Integer> tagCount) {
        String tag = repTag(r);
        return tag == null || tagCount.getOrDefault(tag, 0) < RecConfig.MAX_SAME_REP_TAG;
    }

    private static boolean categoryOk(Scored r, List<Scored> result) {
        int n = RecConfig.MAX_SAME_CATEGORY_RUN;
        if (result.size() < n) {
            return true;
        }
        for (Scored x : result.subList(result.size() - n, result.size())) {
            if (!group(x).equals(group(r))) {
                return true;
            }
        }
        return false;
    }

    /** 정렬 + 다양성 규칙을 적용한 상위 topN개 ("오늘의 추천") */
    public List<Scored> rank(List<Scored> scored, int topN) {
        return pickInOrder(scored, topN, topN, List.of());
    }

    /** 무한 스크롤용 전체 순서. 제외 안 된 옷이 모두 한 번씩, 규칙은 10개 묶음마다 */
    public List<Scored> feedOrder(List<Scored> scored, List<String> shown) {
        return pickInOrder(scored, null, RecConfig.SCROLL_PAGE_SIZE, shown == null ? List.of() : shown);
    }

    // ───────────────────────── 홈 화면 ─────────────────────────

    /** 홈 섹션: 오늘의 추천 → 상의·하의·아우터·원피스(각 4개) → 추천 코디 */
    public List<Section> homeFeed(Body body, Collection<Product> items, Map<String, Double> pref, String season,
                                  String mode) {
        List<Scored> scored = scoreByMode(mode, body, items, pref, season);
        List<Section> sections = new ArrayList<>();
        sections.add(new Section("오늘의 추천", rank(scored, RecConfig.TOP_N), null));
        List<Scored> ordered = byScore(scored);
        for (String g : RecConfig.CATEGORY_ORDER) {
            List<Scored> picked = ordered.stream().filter(r -> g.equals(group(r)))
                    .limit(RecConfig.CATEGORY_TOP_N).toList();
            sections.add(new Section(RecConfig.CATEGORY_TITLES.get(g), picked, null));
        }
        sections.add(new Section("추천 코디", null, outfits(scored, body, mode, RecConfig.OUTFIT_TOP_N)));
        return sections;
    }

    /** 상의 × 하의 코디 상위 topN세트. 같은 상의는 한 번만 */
    public List<Outfit> outfits(List<Scored> scored, Body body, String mode, int topN) {
        List<Scored> ordered = byScore(scored);
        List<Scored> tops = ordered.stream().filter(r -> "top".equals(group(r))).toList();
        List<Scored> bottoms = ordered.stream().filter(r -> "bottom".equals(group(r))).toList();
        List<Outfit> combos = new ArrayList<>();
        for (Scored t : tops) {
            for (Scored b : bottoms) {
                double bonus = "body".equals(mode)
                        ? PyRound.round(matching.outfitBonus(body, t.tags(), b.tags()), 4) : 0.0;
                double score = (t.score() + b.score()) / 2 + bonus;
                combos.add(new Outfit(t, b, PyRound.round(score, 4), bonus));
            }
        }
        combos.sort(Comparator.comparingDouble((Outfit c) -> -c.score())
                .thenComparing(c -> c.top().id()).thenComparing(c -> c.bottom().id()));
        List<Outfit> result = new ArrayList<>();
        Set<String> usedTops = new HashSet<>();
        for (Outfit c : combos) {
            if (!usedTops.add(c.top().id())) {
                continue;
            }
            result.add(c);
            if (result.size() == topN) {
                break;
            }
        }
        return result;
    }

    // ───────────────────────── 추천 이유 · 학습 ─────────────────────────

    /** 추천 이유 한 문장: B가 만든 문장 앞 2개 */
    public static String reason(Scored r) {
        if (r.excluded()) {
            return RecConfig.REASON_EXCLUDED;
        }
        if (r.reasons().isEmpty()) {
            return RecConfig.REASON_FALLBACK;
        }
        List<String> parts = new ArrayList<>();
        for (String s : r.reasons().subList(0, Math.min(RecConfig.REASON_MAX_TAGS, r.reasons().size()))) {
            parts.add(stripRight(s, ". ") + ".");
        }
        return String.join(" ", parts);
    }

    /** 파이썬 str.rstrip(chars) */
    private static String stripRight(String s, String chars) {
        int end = s.length();
        while (end > 0 && chars.indexOf(s.charAt(end - 1)) >= 0) {
            end--;
        }
        return s.substring(0, end);
    }

    /** 반응 하나로 태그 선호도를 고친 새 Map (원본은 그대로). click +0.05 / like +0.10 / purchase +0.20 / return -0.20 */
    public static Map<String, Double> updatePref(Map<String, Double> pref, Product item, String event) {
        Double w = RecConfig.EVENT_WEIGHTS.get(event);
        if (w == null) {
            throw new IllegalArgumentException("알 수 없는 반응: " + event + " (가능: "
                    + String.join(", ", RecConfig.EVENT_WEIGHTS.keySet()) + ")");
        }
        Map<String, Double> next = new LinkedHashMap<>(pref == null ? Map.of() : pref);
        for (String tag : item.getTags()) {
            double value = next.getOrDefault(tag, 0.0) + w;
            next.put(tag, PyRound.round(Math.min(1.0, Math.max(-1.0, value)), 4));
        }
        return next;
    }

    /** 반응 기록 → 태그 선호도. 최근 50개 반응만 차례로 반영 */
    public static Map<String, Double> prefFromHistory(List<History> history) {
        Map<String, Double> pref = new LinkedHashMap<>();
        int from = Math.max(0, history.size() - RecConfig.PREF_WINDOW);
        for (History h : history.subList(from, history.size())) {
            pref = updatePref(pref, h.item(), h.event());
        }
        return pref;
    }

    /** 최근 긍정 반응 20개 중 1위 타입이 피해야 할 옷이 50% 이상이면 재진단 안내 (긍정 10개 미만이면 판단 안 함) */
    public boolean needRediagnosis(List<History> history, Body body) {
        if (body == null) {
            return false;
        }
        List<Product> positive = history.stream()
                .filter(h -> RecConfig.POSITIVE_EVENTS.contains(h.event())).map(History::item).toList();
        positive = positive.subList(Math.max(0, positive.size() - RecConfig.REDIAG_WINDOW), positive.size());
        if (positive.size() < RecConfig.REDIAG_MIN_EVENTS) {
            return false;
        }
        long mismatched = positive.stream().filter(p -> !matching.matchScore(body, p).avoidTags().isEmpty()).count();
        return (double) mismatched / positive.size() >= RecConfig.REDIAG_RATIO;
    }
}
