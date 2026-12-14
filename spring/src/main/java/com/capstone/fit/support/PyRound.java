package com.capstone.fit.support;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 파이썬 round(x, n)과 똑같이 반올림한다.
 * 파이썬은 double의 정확한 2진 값을 기준으로, 딱 중간이면 짝수 쪽으로 반올림한다.
 * (Math.round와 결과가 다를 수 있어서 따로 둔다. 원본과 점수·순서를 맞추기 위함)
 */
public final class PyRound {

    private PyRound() {
    }

    public static double round(double x, int digits) {
        if (Double.isNaN(x) || Double.isInfinite(x)) {
            return x;
        }
        return new BigDecimal(x).setScale(digits, RoundingMode.HALF_EVEN).doubleValue();
    }
}
