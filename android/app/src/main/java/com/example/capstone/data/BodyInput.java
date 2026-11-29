package com.example.capstone.data;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 사진 분석에 쓰는 키·몸무게·나이. 따로 저장하지 않는다: 분석하는 동안만 메모리에 들고 있다가
 * 체형을 저장하면 지운다 (앱을 끄면 사라진다). 키와 몸무게는 저장한 체형 카드에만 남는다.
 */
public final class BodyInput {

    private static String owner;
    private static float heightCm = -1f;
    private static float weightKg = -1f;
    private static float ageYears = -1f;

    private BodyInput() {
    }

    public static synchronized void save(Context context, float height, float weight, float age) {
        owner = BodyProfileStore.accountKey(context);
        heightCm = height > 0f ? height : -1f;
        weightKg = weight > 0f ? weight : -1f;
        ageYears = age > 0f ? age : -1f;
    }

    /** 메모리의 값을 지운다 */
    public static synchronized void clear(Context context) {
        owner = null;
        heightCm = -1f;
        weightKg = -1f;
        ageYears = -1f;
    }

    /** 없으면 -1 (다른 계정이 넣은 값도 없는 것으로 본다) */
    public static synchronized float height(Context context) {
        return mine(context) ? heightCm : -1f;
    }

    public static synchronized float weight(Context context) {
        return mine(context) ? weightKg : -1f;
    }

    public static synchronized float age(Context context) {
        return mine(context) ? ageYears : -1f;
    }

    private static boolean mine(Context context) {
        return owner != null && owner.equals(BodyProfileStore.accountKey(context));
    }

    /** 지금 분석에 넣은 키·몸무게·나이로 둘레를 어림한다. 하나라도 없거나 범위 밖이면 null. */
    public static BodyPrior.Result prior(Context context, float cardHeightCm) {
        float h = cardHeightCm > 0f ? cardHeightCm : height(context);
        return BodyPrior.estimate(h, weight(context), age(context));
    }

    /** 예전 앱이 파일에 저장해 둔 키·몸무게·나이를 지운다 (앱을 켤 때마다 불러도 결과가 같다) */
    public static void purgeStored(Context context) {
        SharedPreferences prefs = AccountPrefs.survey(context);
        SharedPreferences.Editor editor = prefs.edit();
        for (String key : prefs.getAll().keySet()) {
            for (String base : new String[]{AccountPrefs.INPUT_HEIGHT, AccountPrefs.INPUT_WEIGHT,
                    AccountPrefs.INPUT_AGE, AccountPrefs.SURVEY_HEIGHT}) {
                if (key.equals(base) || key.startsWith(base + "@")) {
                    editor.remove(key);
                }
            }
        }
        editor.apply();
    }
}
