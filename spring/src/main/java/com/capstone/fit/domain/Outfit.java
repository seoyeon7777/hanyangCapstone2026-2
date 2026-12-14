package com.capstone.fit.domain;

/** 추천 코디 한 세트: 상의 + 하의, 점수 = (상의 + 하의) / 2 + 코디 보정 */
public record Outfit(Scored top, Scored bottom, double score, double bonus) {
}
