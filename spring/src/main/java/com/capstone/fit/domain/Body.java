package com.capstone.fit.domain;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * 체형 (A 파트 결과를 C 파트 모양으로). JSON은 {"ratio", "kind", "primary"} (파이썬 API와 같음).
 *
 * @param ratio   S·W·N 비율 (합 1)
 * @param kind    single(1·2위 격차 0.10 이상) | mixed
 * @param primary 1위 타입
 */
public record Body(Map<String, Double> ratio, String kind, String primary) {

    public Body {
        Map<String, Double> ordered = new LinkedHashMap<>();   // 항상 S, W, N 순서
        for (String t : new String[] {"S", "W", "N"}) {
            ordered.put(t, ratio.getOrDefault(t, 0.0));
        }
        ratio = Collections.unmodifiableMap(ordered);
    }

    @JsonIgnore
    public boolean isMixed() {
        return "mixed".equals(kind);
    }

    public double r(String type) {
        return ratio.getOrDefault(type, 0.0);
    }
}
