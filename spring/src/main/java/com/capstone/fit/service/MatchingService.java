package com.capstone.fit.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.capstone.fit.config.AppProperties;
import com.capstone.fit.config.RecConfig;
import com.capstone.fit.domain.Body;
import com.capstone.fit.domain.Product;

/**
 * B 파트: 옷 매칭 (파이썬 matching.py + recommend/matching_b.py).
 *
 * 체형 적합도 body_fit = Σ태그 Σ타입 비율 × 가중치 / 태그 수 → 0~1로 바꾸고,
 * 태그가 적으면 중립 쪽으로 당긴다 (shrink_k). 추천 이유 문장·코디 밸런스 보정도 여기서 만든다.
 */
@Service
public class MatchingService {

    /** C 파트 약속 모양: match_score(body, item) */
    public record Match(double score, boolean excluded, List<String> goodTags, List<String> avoidTags,
                        List<String> reasons) {
    }

    private final MatchRules rules;

    @Autowired
    public MatchingService(AppProperties props) {
        this(MatchRules.load(props.dataDirPath()));
    }

    public MatchingService(MatchRules rules) {
        this.rules = rules;
    }

    public MatchRules rules() {
        return rules;
    }

    /** 가중치표에 있는 태그만, 중복 없이 */
    private List<String> known(List<String> tags) {
        Set<String> seen = new LinkedHashSet<>();
        for (String g : tags) {
            if (rules.weights.containsKey(g)) {
                seen.add(g);
            }
        }
        return new ArrayList<>(seen);
    }

    /** 핏 표기 상태: slim / regular / over / unknown (하나만 읽히면 그 값) */
    static String fitStated(List<String> tags) {
        List<String> found = new ArrayList<>();
        if (tags.contains("fit:slim")) {
            found.add("slim");
        }
        if (tags.contains("fit:over")) {
            found.add("over");
        }
        if (tags.contains("fit:regular")) {
            found.add("regular");
        }
        return found.size() == 1 ? found.get(0) : "unknown";
    }

    /** 단일형 + 1위 타입에서 임계값 이하인 태그가 있으면 제외 (avoid_mode=exclude일 때만) */
    private boolean isExcluded(List<String> knownTags, Body body) {
        if (!"exclude".equals(rules.avoidMode) || body.isMixed()) {
            return false;
        }
        for (String g : knownTags) {
            if (rules.weights.get(g).get(body.primary()) <= rules.avoidThreshold) {
                return true;
            }
        }
        return false;
    }

    /** 0~1 적합도. 제외 대상이면 null */
    Double bodyFit(List<String> tags, Body body) {
        List<String> k = known(tags);
        if (isExcluded(k, body)) {
            return null;
        }
        double span = rules.wMax - rules.wMin;
        double neutral = (0.0 - rules.wMin) / span;
        if (k.isEmpty()) {
            return Math.min(1.0, Math.max(0.0, neutral));
        }
        double raw = 0;
        for (String g : k) {
            for (String t : RecConfig.TYPES) {
                raw += body.r(t) * rules.weights.get(g).get(t);
            }
        }
        raw /= k.size();
        double score = (raw - rules.wMin) / span;
        if (rules.shrinkK > 0) {
            int n = k.size();
            score = neutral + (score - neutral) * n / (n + rules.shrinkK);
        }
        return Math.min(1.0, Math.max(0.0, score));
    }

    /** 혼합 점수에 긍정적으로 기여한 태그의 문장을 reason_max개까지 (기여 큰 순서) */
    List<String> reasons(List<String> tags, Body body) {
        List<String> k = known(tags);
        Map<String, Double> contrib = new LinkedHashMap<>();
        for (String g : k) {
            double c = 0;
            for (String t : RecConfig.TYPES) {
                c += body.r(t) * rules.weights.get(g).get(t);
            }
            contrib.put(g, c);
        }
        List<String> positive = new ArrayList<>(k.stream().filter(g -> contrib.get(g) > 0).toList());
        positive.sort(Comparator.comparingDouble(g -> -contrib.get(g)));   // 안정 정렬: 같으면 입력 순서
        List<String> out = new ArrayList<>();
        for (String g : positive) {
            Map<String, String> byType = rules.reasons.getOrDefault(g, Map.of());
            List<String> types = new ArrayList<>(RecConfig.TYPES.stream()
                    .filter(t -> body.r(t) * rules.weights.get(g).get(t) > 0 && byType.containsKey(t))
                    .toList());
            if (types.isEmpty()) {
                continue;
            }
            types.sort(Comparator.comparingDouble(t -> -body.r(t) * rules.weights.get(g).get(t)));
            String sentence = byType.get(types.get(0));
            if (!out.contains(sentence)) {
                out.add(sentence);
            }
            if (out.size() >= rules.reasonMax) {
                break;
            }
        }
        return out;
    }

    /** 상품 하나의 체형 적합도 (C 파트 약속 모양) */
    public Match matchScore(Body body, Product item) {
        List<String> tags = item.getTags();
        Double fit = bodyFit(tags, body);
        boolean noInfo = known(tags).isEmpty() && "unknown".equals(fitStated(tags));
        if (noInfo && rules.excludeNoInfo) {
            fit = null;   // 태그도 핏 표기도 없는 상품은 추천에서 뺀다
        }
        boolean excluded = fit == null;

        String primary = body.primary();
        List<String> knownWithDup = tags.stream().filter(rules.weights::containsKey).toList();
        List<String> good = new ArrayList<>(knownWithDup.stream()
                .filter(t -> rules.weights.get(t).get(primary) > 0).toList());
        good.sort(Comparator.comparingDouble(t -> -rules.weights.get(t).get(primary)));
        List<String> avoid = knownWithDup.stream().filter(t -> rules.weights.get(t).get(primary) < 0).toList();

        return new Match(excluded ? 0.0 : com.capstone.fit.support.PyRound.round(fit, 4), excluded, good, avoid,
                excluded ? List.of() : reasons(tags, body));
    }

    /** 코디 밸런스 규칙을 적용할 타입과 비중 (config.balance_scope) */
    private Map<String, Double> balanceShares(Body body) {
        Map<String, Double> shares = new LinkedHashMap<>();
        if ("ratio".equals(rules.balanceScope)) {
            for (String t : RecConfig.TYPES) {
                if (body.r(t) > 0) {
                    shares.put(t, body.r(t));
                }
            }
            return shares;
        }
        if (!body.isMixed()) {
            shares.put(body.primary(), 1.0);
            return shares;
        }
        List<String> ranked = new ArrayList<>(RecConfig.TYPES);
        ranked.sort(Comparator.comparingDouble(t -> -body.r(t)));
        String first = ranked.get(0);
        String second = ranked.get(1);
        double total = body.r(first) + body.r(second);
        if (total <= 0) {
            shares.put(first, 1.0);
            return shares;
        }
        shares.put(first, body.r(first) / total);
        shares.put(second, body.r(second) / total);
        return shares;
    }

    private static boolean intersects(Set<String> have, List<String> want) {
        for (String w : want) {
            if (have.contains(w)) {
                return true;
            }
        }
        return false;
    }

    private static boolean ruleHits(MatchRules.BalanceRule rule, List<String> topTags, List<String> bottomTags) {
        if (rule.topAny() == null && rule.bottomAny() == null && rule.eitherAny() == null) {
            return false;
        }
        Set<String> top = new LinkedHashSet<>(topTags);
        Set<String> bottom = new LinkedHashSet<>(bottomTags);
        if (rule.topAny() != null && !intersects(top, rule.topAny())) {
            return false;
        }
        if (rule.bottomAny() != null && !intersects(bottom, rule.bottomAny())) {
            return false;
        }
        if (rule.eitherAny() != null) {
            Set<String> both = new LinkedHashSet<>(top);
            both.addAll(bottom);
            return intersects(both, rule.eitherAny());
        }
        return true;
    }

    /** 코디 보정: 골격별 밸런스 규칙(보너스 +0.10 / 감점 -0.15)을 비율만큼 */
    public double outfitBonus(Body body, List<String> topTags, List<String> bottomTags) {
        double delta = 0;
        for (Map.Entry<String, Double> e : balanceShares(body).entrySet()) {
            for (MatchRules.BalanceRule rule : rules.balance.getOrDefault(e.getKey(), List.of())) {
                if (ruleHits(rule, topTags, bottomTags)) {
                    delta += e.getValue() * rule.value();
                }
            }
        }
        return delta;
    }
}
