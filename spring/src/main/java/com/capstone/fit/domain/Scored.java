package com.capstone.fit.domain;

import java.util.List;

/**
 * 상품 하나의 점수 결과 (파이썬 final_score / general_score 결과와 같은 모양).
 *
 * @param body      체형 적합도 (토글 OFF면 null)
 * @param pref      취향 점수
 * @param trend     계절·인기 점수
 * @param goodTags  1위 타입 기준 어울림 태그 (가중치 큰 순)
 * @param avoidTags 1위 타입 기준 피해야 할 태그
 * @param reasons   B 파트가 만든 추천 이유 문장
 */
public record Scored(Product product, double score, Double body, double pref, double trend, boolean excluded,
                     List<String> goodTags, List<String> avoidTags, List<String> reasons) {

    public String id() {
        return product.getProductId();
    }

    public String clothingType() {
        return product.getClothingType();
    }

    public List<String> tags() {
        return product.getTags();
    }
}
