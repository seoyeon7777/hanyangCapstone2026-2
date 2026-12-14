package com.capstone.fit.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.capstone.fit.config.RecConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * B 파트 규칙 파일(data/*.json)을 읽은 값. 파이썬 matching.load_rules()와 같다.
 * 가중치·문장·코디 규칙은 파일에서 읽고, 자바 코드에는 숫자를 두지 않는다 (파이썬과 같은 파일을 같이 쓴다).
 */
public final class MatchRules {

    /** 코디 밸런스 규칙 한 줄 (balance.json) */
    public record BalanceRule(String name, List<String> topAny, List<String> bottomAny, List<String> eitherAny,
                              double value) {
    }

    /** 태그 → {S, W, N} 가중치 (입력 순서 유지) */
    public final Map<String, Map<String, Double>> weights;
    /** 태그 → {타입 → 이유 문장} */
    public final Map<String, Map<String, String>> reasons;
    /** 타입 → 밸런스 규칙 목록 */
    public final Map<String, List<BalanceRule>> balance;
    public final double wMin;
    public final double wMax;

    // config.json
    public final boolean excludeNoInfo;
    public final String avoidMode;
    public final double avoidThreshold;
    public final double shrinkK;
    public final int reasonMax;
    public final String balanceScope;

    private MatchRules(Map<String, Map<String, Double>> weights, Map<String, Map<String, String>> reasons,
                       Map<String, List<BalanceRule>> balance, JsonNode config) {
        this.weights = Collections.unmodifiableMap(weights);
        this.reasons = Collections.unmodifiableMap(reasons);
        this.balance = Collections.unmodifiableMap(balance);
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        for (Map<String, Double> row : weights.values()) {
            for (double v : row.values()) {
                min = Math.min(min, v);
                max = Math.max(max, v);
            }
        }
        this.wMin = min;
        this.wMax = max;
        this.excludeNoInfo = config.path("exclude_no_info").asBoolean(true);
        this.avoidMode = config.path("avoid_mode").asText("penalty");
        this.avoidThreshold = config.path("avoid_threshold").asDouble(-3);
        this.shrinkK = config.path("shrink_k").asDouble(0);
        this.reasonMax = config.path("reason_max").asInt(2);
        this.balanceScope = config.path("balance_scope").asText("flag");
        if (!"flag".equals(balanceScope) && !"ratio".equals(balanceScope)) {
            throw new IllegalStateException("config.balance_scope는 \"flag\" 또는 \"ratio\"여야 합니다");
        }
    }

    /** 폴더에서 tag_weight.json · reasons.json · balance.json · config.json을 읽는다. */
    public static MatchRules load(Path dataDir) {
        ObjectMapper om = new ObjectMapper();
        try {
            JsonNode tagNode = om.readTree(Files.readString(dataDir.resolve("tag_weight.json"))).path("tags");
            Map<String, Map<String, Double>> weights = new LinkedHashMap<>();
            for (Iterator<Map.Entry<String, JsonNode>> it = tagNode.fields(); it.hasNext(); ) {
                Map.Entry<String, JsonNode> e = it.next();
                Map<String, Double> row = new LinkedHashMap<>();
                for (String t : RecConfig.TYPES) {
                    row.put(t, e.getValue().path(t).asDouble());
                }
                weights.put(e.getKey(), Collections.unmodifiableMap(row));
            }

            JsonNode reasonNode = om.readTree(Files.readString(dataDir.resolve("reasons.json"))).path("reasons");
            Map<String, Map<String, String>> reasons = new LinkedHashMap<>();
            for (Iterator<Map.Entry<String, JsonNode>> it = reasonNode.fields(); it.hasNext(); ) {
                Map.Entry<String, JsonNode> e = it.next();
                Map<String, String> byType = new LinkedHashMap<>();
                e.getValue().fields().forEachRemaining(x -> byType.put(x.getKey(), x.getValue().asText()));
                reasons.put(e.getKey(), byType);
            }

            Map<String, List<BalanceRule>> balance = new LinkedHashMap<>();
            Path balancePath = dataDir.resolve("balance.json");
            if (Files.exists(balancePath)) {
                JsonNode rules = om.readTree(Files.readString(balancePath)).path("rules");
                for (Iterator<Map.Entry<String, JsonNode>> it = rules.fields(); it.hasNext(); ) {
                    Map.Entry<String, JsonNode> e = it.next();
                    List<BalanceRule> list = new ArrayList<>();
                    for (JsonNode r : e.getValue()) {
                        list.add(new BalanceRule(r.path("name").asText(), strings(r, "top_any"),
                                strings(r, "bottom_any"), strings(r, "either_any"), r.path("value").asDouble()));
                    }
                    balance.put(e.getKey(), list);
                }
            }

            JsonNode config = om.readTree(Files.readString(dataDir.resolve("config.json")));
            return new MatchRules(weights, reasons, balance, config);
        } catch (IOException e) {
            throw new UncheckedIOException("B 파트 규칙 파일을 읽지 못했습니다: " + dataDir, e);
        }
    }

    /** 키가 없으면 null (조건 없음), 있으면 문자열 목록 */
    private static List<String> strings(JsonNode node, String key) {
        if (!node.has(key)) {
            return null;
        }
        List<String> out = new ArrayList<>();
        node.get(key).forEach(x -> out.add(x.asText()));
        return out;
    }
}
