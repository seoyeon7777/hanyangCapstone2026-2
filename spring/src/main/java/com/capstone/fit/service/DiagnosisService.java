package com.capstone.fit.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.capstone.fit.config.RecConfig;
import com.capstone.fit.domain.Body;
import com.capstone.fit.support.PyRound;

/**
 * A 파트: 체형 진단 (파이썬 body_profile.py의 새 15문항 설문, "version": 2).
 *
 * 보기 A = 스트레이트, B = 웨이브, C = 내추럴에 2점 × 문항 가중치.
 * 답한 문항(7~15개, 앞에서부터)의 최고점으로 나눠 비율로 바꾸고,
 * 1·2위 차이가 0.10보다 작으면 혼합형이다. 카메라 치수는 쓰지 않는다 (팀 결정: 설문만).
 */
@Service
public class DiagnosisService {

    public static final int SURVEY_MIN = 7;
    public static final double MIX_GAP = 0.10;

    /** 설문 문항 하나 */
    public record Question(String key, String text, double weight, List<String> choices) {
    }

    /** 진단 결과 (파이썬 classify() 결과와 같은 키) */
    public record Diagnosis(Map<String, Double> ratios, String primary, String secondary, double confidence,
                            boolean isMixed) {

        /** C 파트 body 모양으로 (matching_b.from_profile) */
        public Body toBody() {
            return new Body(Map.copyOf(ratios), isMixed ? "mixed" : "single", primary);
        }
    }

    /** 15문항 (앱 설문 화면과 같은 순서·문구) */
    public static final List<Question> SURVEY15 = List.of(
            q(1, "목의 길이와 특징은?", 1.0,
                    "목이 비교적 짧고 탄탄하며 두께감이 있다.", "목이 길고 가늘며 여리여리하다.", "목의 힘줄이나 뼈가 도드라져 보인다."),
            q(2, "쇄골은 어떻게 보이나?", 1.0,
                    "쇄골이 크게 드러나지 않는다.", "쇄골이 가늘고 선명하게 보인다.", "쇄골이 굵거나 뼈의 윤곽이 뚜렷하다."),
            q(3, "어깨의 특징은?", 1.5,
                    "어깨가 둥글고 두께감이 있다.", "어깨가 좁거나 부드럽게 내려간다.", "어깨뼈가 크거나 각진 느낌이 있다."),
            q(4, "상체를 옆에서 보면?", 1.0,
                    "가슴과 등 쪽에 입체적인 두께감이 있다.", "상체가 얇고 납작한 편이다.", "두께보다 뼈대나 골격이 눈에 띈다."),
            q(5, "가슴과 허리의 위치는?", 1.0,
                    "가슴과 허리선이 비교적 높은 편이다.", "가슴과 허리선이 비교적 낮은 편이다.", "위치보다 전체적인 골격의 직선감이 두드러진다."),
            q(6, "허리의 특징은?", 1.0,
                    "허리 위치가 높고 탄탄한 느낌이다.", "허리가 길어 보이고 곡선이 부드럽다.", "허리 굴곡보다 골반뼈나 골격이 눈에 띈다."),
            q(7, "골반과 엉덩이의 특징은?", 1.0,
                    "엉덩이가 높고 입체적으로 볼륨감이 있다.", "엉덩이 볼륨이 아래쪽에 있고 부드럽다.", "골반뼈가 뚜렷하고 직선적인 느낌이다."),
            q(8, "팔과 다리의 특징은?", 1.0,
                    "살과 근육이 탄탄하고 입체적이다.", "가늘고 부드러우며 살이 말랑하다.", "길거나 관절과 뼈의 윤곽이 두드러진다."),
            q(9, "손목의 특징은?", 1.0,
                    "손목이 둥글고 두께감이 있다.", "손목이 가늘고 납작하다.", "손목뼈가 크거나 튀어나와 보인다."),
            q(10, "손과 손가락의 특징은?", 1.0,
                    "손바닥에 두께감이 있고 손가락이 탄탄하다.", "손이 얇고 손가락이 가늘다.", "손마디가 크고 관절이 뚜렷하다."),
            q(11, "무릎과 발목의 특징은?", 1.0,
                    "관절이 작거나 살에 덮여 둥글게 보인다.", "관절이 작고 가느다란 느낌이다.", "무릎뼈와 복사뼈가 크고 선명하다."),
            q(12, "살이 찌면 어디에 먼저 붙는 편인가?", 1.0,
                    "상체, 가슴, 배, 팔뚝", "허벅지, 엉덩이, 하체", "특정 부위보다 전신에 비교적 고르게 붙는다."),
            q(13, "피부와 살의 촉감은?", 1.0,
                    "탄력 있고 단단한 편이다.", "부드럽고 말랑한 편이다.", "살보다 뼈나 힘줄의 존재감이 크다."),
            q(14, "몸 전체의 실루엣은?", 1.5,
                    "입체적이고 탄탄하며 볼륨감이 있다.", "곡선적이고 부드러우며 섬세하다.", "직선적이고 프레임이 크거나 각진 편이다."),
            q(15, "어떤 옷에서 체형의 장점이 잘 드러나나?", 0.5,
                    "깔끔한 정사이즈 셔츠와 일자핏", "허리선을 강조한 짧은 상의와 부드러운 소재", "여유 있는 셔츠와 루즈한 실루엣"));

    /** 동점일 때 먼저 보는 문항: 전체 실루엣(Q14) → 어깨(Q3) */
    private static final List<String> TIE_QUESTIONS = List.of("q14", "q3");

    private static Question q(int n, String text, double weight, String a, String b, String c) {
        return new Question("q" + n, text, weight, List.of(a, b, c));
    }

    /** 답 1·2·3 → 타입 */
    private static String optionType(int option) {
        return switch (option) {
            case 1 -> "S";
            case 2 -> "W";
            case 3 -> "N";
            default -> null;
        };
    }

    /** 1, "1", 1.0 모두 정수 1로. 안 되면 null (파이썬 _to_option) */
    static Integer toOption(Object v) {
        if (v == null) {
            return null;
        }
        double f;
        if (v instanceof Number n) {
            f = n.doubleValue();
        } else {
            try {
                f = Double.parseDouble(v.toString().trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        if (Double.isNaN(f) || Double.isInfinite(f) || f != Math.rint(f)) {
            return null;
        }
        return (int) f;
    }

    private static boolean blank(Object v) {
        return v == null || "".equals(v);
    }

    /** q1부터 이어서 답한 문항 */
    private static List<Question> answered(Map<String, ?> answers) {
        List<Question> out = new ArrayList<>();
        for (Question q : SURVEY15) {
            if (blank(answers.get(q.key()))) {
                break;
            }
            out.add(q);
        }
        return out;
    }

    /** 설문 답 검증. 틀리면 InputException (서버 응답은 400) */
    static void validate(Map<String, ?> answers) {
        if (answers == null || answers.isEmpty()) {
            throw new InputException("설문 답이 없습니다.");
        }
        Integer version = toOption(answers.get("version"));
        if (version == null || version != 2) {
            throw new InputException("웹 설문은 새 15문항(\"version\": 2)만 받습니다.");
        }
        List<Question> done = answered(answers);
        if (done.size() < SURVEY_MIN) {
            throw new InputException("설문 q" + (done.size() + 1) + "에 답하지 않았습니다. 최소 " + SURVEY_MIN
                    + "문항은 답해야 합니다.");
        }
        for (Question q : SURVEY15) {
            if (!done.contains(q) && !blank(answers.get(q.key()))) {
                throw new InputException("설문 " + q.key() + " 앞의 문항에 답하지 않았습니다.");
            }
        }
        for (Question q : done) {
            Integer opt = toOption(answers.get(q.key()));
            if (opt == null || opt < 1 || opt > 3) {
                throw new InputException("설문 " + q.key() + "의 답은 1·2·3 중 하나여야 합니다: " + answers.get(q.key()));
            }
        }
    }

    /** 동점일 때 체형 순서: Q14 → Q3 → 마지막 문항부터 거꾸로 본 답 */
    static List<String> tieOrder(Map<String, ?> answers) {
        List<Question> done = answered(answers);
        List<String> keys = new ArrayList<>(TIE_QUESTIONS);
        for (int i = done.size() - 1; i >= 0; i--) {
            String k = done.get(i).key();
            if (!TIE_QUESTIONS.contains(k)) {
                keys.add(k);
            }
        }
        List<String> order = new ArrayList<>();
        for (String k : keys) {
            Integer opt = toOption(answers.get(k));
            String t = opt == null ? null : optionType(opt);
            if (t != null && !order.contains(t)) {
                order.add(t);
            }
        }
        for (String t : RecConfig.TYPES) {
            if (!order.contains(t)) {
                order.add(t);
            }
        }
        return order;
    }

    /** 설문으로 체형 진단 (파이썬 classify(answers)와 같은 결과) */
    public Diagnosis classify(Map<String, ?> answers) {
        validate(answers);
        List<Question> done = answered(answers);

        Map<String, Double> raw = new LinkedHashMap<>();
        Map<String, Double> top = new LinkedHashMap<>();
        for (String t : RecConfig.TYPES) {
            raw.put(t, 0.0);
            top.put(t, 0.0);
        }
        for (Question q : done) {
            String chosen = optionType(toOption(answers.get(q.key())));
            for (String t : RecConfig.TYPES) {
                raw.put(t, raw.get(t) + (t.equals(chosen) ? 2 : 0) * q.weight());
                top.put(t, top.get(t) + 2 * q.weight());   // 타입마다 최고점 2점 × 가중치
            }
        }
        Map<String, Double> scaled = new LinkedHashMap<>();
        double total = 0;
        for (String t : RecConfig.TYPES) {
            scaled.put(t, raw.get(t) / top.get(t));
            total += scaled.get(t);
        }
        Map<String, Double> ratios = new LinkedHashMap<>();
        for (String t : RecConfig.TYPES) {
            ratios.put(t, total == 0 ? 1.0 / 3 : scaled.get(t) / total);
        }

        List<String> tie = tieOrder(answers);
        List<String> ranked = new ArrayList<>(RecConfig.TYPES);
        ranked.sort(Comparator.<String>comparingDouble(t -> -PyRound.round(ratios.get(t), 9))
                .thenComparingInt(tie::indexOf));
        String first = ranked.get(0);
        String second = ranked.get(1);
        double confidence = ratios.get(first) - ratios.get(second);
        return new Diagnosis(ratios, first, second, confidence, confidence < MIX_GAP);
    }

    /**
     * S·W·N 비율 → body (파이썬 feed_api.make_body). 합이 1이 아니면 1로 맞춘다.
     * 1·2위 격차가 0.10 이상이면 단일형 (부동소수 오차 때문에 소수 6자리에서 반올림해 비교).
     */
    public static Body bodyFromRatio(Map<String, ?> raw) {
        Map<String, Double> ratio = new LinkedHashMap<>();
        for (String t : RecConfig.TYPES) {
            Object v = raw.get(t);
            double d;
            if (v == null) {
                d = 0;
            } else if (v instanceof Number n && !(v instanceof Boolean)) {
                d = n.doubleValue();
            } else if (v instanceof String s) {
                try {
                    d = Double.parseDouble(s.trim());
                } catch (NumberFormatException e) {
                    throw new InputException("ratio는 S, W, N 숫자여야 합니다");
                }
            } else {
                throw new InputException("ratio는 S, W, N 숫자여야 합니다");
            }
            if (Double.isNaN(d) || Double.isInfinite(d)) {
                throw new InputException("ratio에 NaN·무한대는 쓸 수 없습니다");
            }
            ratio.put(t, d);
        }
        double sum = 0;   // 파이썬 sum()처럼 차례로 더한다 (스트림 sum은 보정 덧셈이라 끝자리가 다를 수 있다)
        for (String t : RecConfig.TYPES) {
            sum += ratio.get(t);
        }
        final double total = sum;
        if (total <= 0 || ratio.values().stream().anyMatch(x -> x < 0)) {
            throw new InputException("ratio는 0 이상이고 합이 0보다 커야 합니다");
        }
        ratio.replaceAll((t, v) -> v / total);
        List<String> ranked = new ArrayList<>(RecConfig.TYPES);
        ranked.sort(Comparator.comparingDouble(t -> -ratio.get(t)));
        String primary = ranked.get(0);
        double gap = ratio.get(primary) - ratio.get(ranked.get(1));
        String kind = PyRound.round(gap, 6) >= RecConfig.SINGLE_TYPE_GAP ? "single" : "mixed";
        return new Body(Map.copyOf(ratio), kind, primary);
    }

    /** 잘못된 설문 답 */
    public static class InputException extends RuntimeException {
        public InputException(String message) {
            super(message);
        }
    }
}
