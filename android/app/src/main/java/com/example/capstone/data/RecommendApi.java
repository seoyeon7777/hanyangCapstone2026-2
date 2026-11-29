package com.example.capstone.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import com.example.capstone.BuildConfig;
import com.example.capstone.login.LoginSession;
import com.example.capstone.ui.BodyTypeActivity;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * =========================
 * 추천 서버(저장소 맨 위 app.py) 연결
 * =========================
 *
 * 홈 피드: POST /api/feed/scroll  → 알고리즘 순서대로 page번째 묶음
 * 사용자 반응: POST /api/feed/event → 클릭·찜을 보내면 다음 추천 순서에 반영
 *
 * 서버 켜기: 저장소 맨 위에서 python app.py
 * 자세한 요청·응답 모양은 recommend/안드로이드_연결가이드.md
 */
public final class RecommendApi {

    // 에뮬레이터에서는 10.0.2.2가 PC를 가리킨다.
    // 실제 휴대폰이면 서버 화면에 찍힌 PC IP로 바꾼다. 예) "http://192.168.0.12:5000"
    // 서버 주소는 android/local.properties의 recommend.baseUrl에서 읽는다 (없으면 에뮬레이터 주소 http://10.0.2.2:5000)
    public static final String BASE_URL = BuildConfig.RECOMMEND_BASE_URL;

    public static final String MODE_BODY = "body";        // 토글 ON: 골격 맞춤 추천
    public static final String MODE_GENERAL = "general";  // 토글 OFF: 일반 추천

    public static final int PAGE_SIZE = 10;

    // Supabase(싱가포르)를 쓰면 첫 요청이 느릴 수 있어서 넉넉하게
    /** 사용자에게 보여 주는 오류 안내 (서버·DB·요청 같은 내부 말은 쓰지 않는다) */
    public static final String MSG_CONNECT_FAIL = "연결에 실패했어요. 잠시 후 다시 시도해 주세요.";
    /** 홈 스크롤 중 실패: 앱이 잠시 뒤 알아서 다시 불러오므로 기다리라고만 안내한다 */
    public static final String MSG_WAIT = "연결에 실패했어요. 잠시만 기다려 주세요.";
    /**
     * 화면에 보여 줄 오류 문구. 400대 요청 오류는 서버가 개발자용 문구를 보내므로 쓰지 않고 일반 안내로 바꾼다
     * (코드 자체는 그대로 넘겨서 화면이 400을 따로 처리할 수 있다)
     */
    private static String userMessage(int code, String serverMessage) {
        return code >= 400 && code < 500 ? MSG_REQUEST_FAIL : serverMessage;
    }

    public static final String MSG_SERVER_ERROR = "서버에 오류가 나서 실패했어요. 잠시 후 다시 시도해 주세요.";
    public static final String MSG_READ_FAIL = "서버 응답을 읽지 못했어요. 잠시 후 다시 시도해 주세요.";
    public static final String MSG_REQUEST_FAIL = "문제가 생겨 요청하지 못했어요. 잠시 후 다시 시도해 주세요.";
    private static final int TIMEOUT_MS = 10000;

    // 클릭·찜 기록은 화면과 상관없으니 짧게 기다린다 (주소가 틀려도 기록이 쌓여 늦어지지 않게)
    private static final int EVENT_TIMEOUT_MS = 3000;

    // 연결 실패 뒤 기록을 쉬는 시간·재진단 안내 쉬는 기간은 RecommendTiming에 있다

    private static final String PREF_NAME = "recommend";
    private static final String KEY_REDIAG_SHOWN_AT = "rediag_notice_shown_at";

    // 주문번호 → 그 주문에 들어 있던 서버 상품 id 목록 (반품할 때 return을 보내려고 기기에 저장)
    private static final String KEY_ORDER_PRODUCTS = "order_server_products";

    // 찜한 서버 상품 {product_id: {name, brand, price, category}}은 로그인 계정별로 기기에 저장한다 (AccountPrefs)
    // [여기에 DB 입력] 로그인·찜 목록 API가 생기면 서버(wishlists)에서 받아 오게 바꾼다

    // 서버 상품은 product_id마다 Product를 하나만 만든다.
    // 홈을 다시 불러와도 같은 객체를 써서 찜 표시가 유지되고, 찜 탭·상세 화면이 같은 상품을 본다
    private static final Map<String, Product> SERVER_PRODUCTS = new LinkedHashMap<>();

    private static final int SERVER_ID_BASE = 1000;
    private static final int CATALOG_PAGE_SIZE = 50;
    private static final List<String> CATALOG_ORDER = new ArrayList<>();
    private static final List<Runnable> CATALOG_WAITERS = new ArrayList<>();
    private static final List<String> BODY_ORDER = new ArrayList<>();
    private static volatile boolean catalogLoading = false;
    private static volatile long catalogLoadedAt = 0L;
    private static final long CATALOG_REFRESH_MILLIS = 5 * 60 * 1000L;

    // 홈 불러오기와 클릭·찜 기록을 다른 줄로 보낸다 (기록이 밀려도 홈 새로고침이 기다리지 않게)
    private static final ExecutorService FEED_IO = Executors.newSingleThreadExecutor();
    private static final ExecutorService EVENT_IO = Executors.newSingleThreadExecutor();
    // 메인 스레드 핸들러는 처음 쓸 때 만든다 (클래스를 읽기만 해도 만들면 단위 테스트에서 로그인 경로가 깨진다)
    private static Handler mainHandler;

    private static synchronized Handler main() {
        if (mainHandler == null) {
            mainHandler = new Handler(Looper.getMainLooper());
        }
        return mainHandler;
    }

    // 마지막으로 서버에 연결하지 못한 시각 (0이면 연결 문제 없음)
    private static volatile long lastConnectFailAt = 0L;

    private RecommendApi() {
    }

    /** 결과는 항상 화면(메인) 스레드에서 불린다. */
    public interface Callback<T> {
        void onSuccess(T result);

        /** code: 서버가 돌려준 HTTP 코드. 서버에 아예 연결하지 못했으면 0 */
        void onError(int code, String message);
    }

    /** 홈 피드 한 묶음 */
    public static class FeedPage {
        public final List<Product> items;
        public final boolean hasMore;
        /** 진단된 1위 체형 S / W / N. 토글 OFF이고 진단 기록이 없으면 빈 문자열 */
        public final String primary;

        FeedPage(List<Product> items, boolean hasMore, String primary) {
            this.items = items;
            this.hasMore = hasMore;
            this.primary = primary;
        }
    }

    // =========================
    // 홈 피드 체형 (대표 체형 / 최근 설문)
    // =========================

    private static String typeCode(String label) {

        if (label == null) {
            return null;
        }

        switch (label) {
            case "스트레이트":
                return "S";
            case "웨이브":
                return "W";
            case "내추럴":
                return "N";
            default:
                return null;
        }
    }

    /**
     * 홈 추천에 보낼 체형 입력. 순서:
     * 1) 대표 체형 카드에 저장한 설문 답 → 서버가 진단 (설문을 다시 하면 결과 화면과 홈 체형이 같아진다)
     * 2) 옛 카드라 설문 답이 없으면 카드의 체형 이름을 100%로
     * 3) 대표 체형이 없으면: 비로그인은 최근 설문 답, 로그인했으면 null (저장한 체형만 쓴다). 아무것도 없으면 null
     */
    private static JSONObject bodyInput(Context context) throws JSONException {

        BodyProfileStore.Profile active = BodyProfileStore.getActive(context);

        if (active != null) {

            if (active.surveyAnswers != null) {
                JSONObject input = new JSONObject();
                input.put("answers", answersJson(active.surveyAnswers));
                return input;
            }

            String activeType = typeCode(active.bodyType);

            if (activeType != null) {
                JSONObject ratio = new JSONObject();
                ratio.put(activeType, 1.0);

                JSONObject bodyJson = new JSONObject();
                bodyJson.put("ratio", ratio);

                JSONObject input = new JSONObject();
                input.put("body", bodyJson);
                return input;
            }
        }

        int[] answers = BodyTypeActivity.homeSurveyAnswers(context);

        if (answers == null) {
            return null;
        }

        JSONObject input = new JSONObject();
        input.put("answers", answersJson(answers));
        return input;
    }

    private static JSONObject answersJson(int[] answers) throws JSONException {

        JSONObject answerJson = new JSONObject();

        // 새 15문항 설문 답이라는 표시 (서버가 이 표로 채점한다. 답은 7~15개)
        answerJson.put("version", BodyProfileStore.SURVEY_VERSION);

        for (int i = 0; i < answers.length; i++) {
            answerJson.put("q" + (i + 1), answers[i]);
        }

        return answerJson;
    }

    /** 골격 맞춤 추천에 쓸 체형 정보가 있는지 (대표 체형 또는 설문) */
    public static boolean hasBodyInput(Context context) {

        try {
            return bodyInput(context) != null;
        } catch (JSONException e) {
            return false;
        }
    }

    /** 서버 체형 진단 결과가 있는지 (대표 체형 카드 또는 최근 설문 결과). 답만 저장된 설문은 아니다 */
    public static boolean hasDiagnosis(Context context) {

        BodyProfileStore.Profile active = BodyProfileStore.getActive(context);

        return (active != null && typeCode(active.bodyType) != null)
                || BodyTypeActivity.lastSurveyType(context) >= 0;
    }

    /** 홈이 체형이 바뀌었는지 알아챌 때 쓰는 값 (계정 + 설문 시각 + 대표 체형 카드) */
    public static String bodyInputKey(Context context) {

        BodyProfileStore.Profile active = BodyProfileStore.getActive(context);

        return BodyProfileStore.accountKey(context)
                + "/" + BodyTypeActivity.lastSurveyTime(context)
                + "/" + (active == null ? "" : active.id + "@" + active.savedAt);
    }

    // =========================
    // 홈 피드 (무한 스크롤)
    // =========================

    /**
     * 대표 체형(BodyProfileStore)에서 서버 A 파트가 받는 치수(cm)를 꺼낸다.
     * height·shoulder_width·arm_length·upper_body_length·leg_length 5개가 모두 있어야 하고,
     * 가슴두께(chest_depth)와 어깨 경사각(shoulder_slope)은 있으면 같이 보낸다. 없으면 null.
     * 지금은 쓰지 않는다 (팀 결정 10/24: 체형 진단은 설문만). 치수를 다시 쓰기로 하면 loadFeed·diagnose에 넘긴다
     */
    public static JSONObject cameraMeasurements(Context context) {

        BodyProfileStore.Profile profile = BodyProfileStore.getActive(context);

        if (profile == null) {
            return null;
        }

        float shoulder = profile.part("SHOULDER");
        float arm = profile.part("ARM_LENGTH");
        float torso = profile.part("BACK_LENGTH");
        float leg = profile.part("LEG_LENGTH");

        if (profile.heightCm <= 0f || shoulder <= 0f || arm <= 0f || torso <= 0f || leg <= 0f) {
            return null;
        }

        try {
            JSONObject m = new JSONObject();
            m.put("height", profile.heightCm);
            m.put("shoulder_width", shoulder);
            m.put("arm_length", arm);
            m.put("upper_body_length", torso);
            m.put("leg_length", leg);

            float chestDepth = profile.part("CHEST_DEPTH");
            float slope = profile.part("SHOULDER_SLOPE");

            if (chestDepth > 0f) {
                m.put("chest_depth", chestDepth);
            }

            if (slope > 0f) {
                m.put("shoulder_slope", slope);
            }

            return m;

        } catch (JSONException e) {
            return null;
        }
    }

    /**
     * 홈 피드 다음 묶음.
     * shown: 지금 화면에 이미 있는 서버 상품 product_id (위에서부터 순서대로).
     * 서버는 이 상품들을 그 순서로 고정하고 그 뒤를 이어 준다
     * → 스크롤 도중 클릭·찜으로 추천 순서가 바뀌어도 같은 상품이 두 번 나오거나 빠지지 않는다.
     */
    public static void loadFeed(
            Context context,
            String mode,
            int page,
            List<String> shown,
            Callback<FeedPage> callback
    ) {
        JSONObject body = new JSONObject();

        try {
            putUserId(context, body);
            body.put("mode", mode);
            body.put("page", page);
            body.put("size", PAGE_SIZE);
            body.put("shown", new JSONArray(shown));

            // 체형(설문 답 또는 대표 체형)을 매번 같이 보낸다.
            // 서버가 메모리 저장소로 돌 때 서버를 다시 켜도 체형을 바로 다시 진단할 수 있다.
            // 카메라 치수는 보내지 않는다 (팀 결정: 체형 진단은 설문만. 서버 rec_config.DIAGNOSIS_USE_MEASUREMENTS)
            JSONObject input = bodyInput(context);

            if (input != null) {
                for (Iterator<String> keys = input.keys(); keys.hasNext(); ) {
                    String key = keys.next();
                    body.put(key, input.get(key));
                }
            }
        } catch (JSONException e) {
            callback.onError(0, MSG_REQUEST_FAIL);
            return;
        }

        Context appContext = context.getApplicationContext();

        post("/api/feed/scroll", body, new Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                try {
                    callback.onSuccess(parsePage(appContext, result));
                } catch (JSONException e) {
                    callback.onError(0, MSG_READ_FAIL);
                }
            }

            @Override
            public void onError(int code, String message) {
                callback.onError(code, userMessage(code, message));
            }
        });
    }

    private static FeedPage parsePage(Context context, JSONObject result) throws JSONException {

        JSONArray array = result.getJSONArray("items");
        List<Product> items = new ArrayList<>();

        for (int i = 0; i < array.length(); i++) {
            items.add(toProduct(context, array.getJSONObject(i)));
        }

        JSONObject body = result.optJSONObject("body");
        String primary = body == null ? "" : body.optString("primary", "");

        return new FeedPage(items, result.optBoolean("has_more", false), primary);
    }

    /**
     * 서버 상품 → 앱 Product.
     * 가격·브랜드는 서버가 DB(Supabase)를 쓸 때만 온다. 없으면 브랜드 자리에 종류, 가격은 0(카드에서 숨김)
     */
    private static Product toProduct(Context context, JSONObject item) throws JSONException {

        String serverId = item.getString("product_id");
        String category = categoryName(item.optString("clothing_type"));
        String brand = item.optString("brand", "");
        String shownBrand = brand.isEmpty() ? category : brand;
        String name = item.getString("product_name");
        int price = item.optInt("price", 0);
        Product product = SERVER_PRODUCTS.get(serverId);
        boolean changed = false;

        if (product == null) {
            // 서버 상품은 DummyData와 번호가 겹치지 않게 id를 -1로 둔다 (상세 화면은 이름만 보여 준다)
            product = newServerProduct(serverId, shownBrand, name, price);
            product.setLiked(likedJson(context).has(serverId));
        } else {
            // 같은 객체를 다시 써서 찜·장바구니 상태는 유지하고, 이름·브랜드·가격은 받은 값으로 바꾼다
            // (DB에서 가격을 바꾸면 앱을 다시 켜지 않아도 반영되게)
            changed = product.updateServerDetails(shownBrand, name, price);
        }

        List<String> seasons = new ArrayList<>();
        JSONArray seasonArray = item.optJSONArray("seasons");

        if (seasonArray != null) {
            for (int i = 0; i < seasonArray.length(); i++) {
                seasons.add(seasonArray.getString(i));
            }
        }

        product.setFilterInfo(category, null, null, seasonNames(seasons));
        if (item.has("image_url")) {
            product.setImageUrl(item.optString("image_url", ""));
        }
        if (item.has("description")) {
            // 값이 null이면 "null"이라는 글자가 되지 않게 빈 문자열로
            product.setDescription(item.isNull("description") ? "" : item.optString("description", ""));
        }
        product.setDataSource(item.optString("data_source", ""));
        product.setNewArrival(item.optBoolean("is_new", false));
        JSONArray colorArray = item.optJSONArray("colors");
        if (colorArray != null) {
            List<String> optionColors = new ArrayList<>();
            for (int i = 0; i < colorArray.length(); i++) {
                optionColors.add(colorArray.getString(i));
            }
            product.setOptionColors(optionColors);
        }
        product.setSizeTable(sizeTableRows(item.optJSONObject("size_table")));
        product.setBannerSlot(item.optString("banner", ""));
        // 추천 이유는 토글(ON/OFF)마다 달라서 받을 때마다 새로 넣는다
        product.setServerInfo(serverId, item.optString("reason", ""));

        if (changed && product.isLiked()) {
            refreshLikedInfo(context, product);   // 찜 탭이 앱을 다시 켠 뒤에도 새 가격을 보여 주게
        }

        return product;
    }

    /** {"sizes": ["S",..], "rows": [{"name", "values"}]} → 표의 줄 목록(첫 줄은 제목). 모양이 틀리면 표를 보여 주지 않는다 */
    static List<String[]> sizeTableRows(JSONObject table) {
        List<String[]> result = new ArrayList<>();
        if (table == null) {
            return result;
        }
        JSONArray sizes = table.optJSONArray("sizes");
        JSONArray rows = table.optJSONArray("rows");
        if (sizes == null || rows == null || sizes.length() == 0 || rows.length() == 0) {
            return result;
        }
        String[] header = new String[sizes.length() + 1];
        header[0] = "부위";
        for (int i = 0; i < sizes.length(); i++) {
            header[i + 1] = sizes.optString(i);
        }
        result.add(header);
        for (int r = 0; r < rows.length(); r++) {
            JSONObject row = rows.optJSONObject(r);
            JSONArray values = row == null ? null : row.optJSONArray("values");
            if (values == null || values.length() != sizes.length()) {
                return new ArrayList<>();
            }
            String[] line = new String[header.length];
            line[0] = row.optString("name");
            for (int i = 0; i < values.length(); i++) {
                line[i + 1] = values.optString(i);
            }
            result.add(line);
        }
        return result;
    }

    private static synchronized Product newServerProduct(String serverId, String brand, String name, int price) {
        Product product = new Product(SERVER_ID_BASE + SERVER_PRODUCTS.size() + 1, brand, name, price);
        product.setServerInfo(serverId, "");
        SERVER_PRODUCTS.put(serverId, product);
        DummyData.addServerProduct(product);
        return product;
    }

    public static synchronized Product rememberServerProduct(String serverId, String brand, String name,
                                                             int price, String category) {
        Product product = SERVER_PRODUCTS.get(serverId);
        if (product != null) {
            return product;
        }
        product = newServerProduct(serverId, brand, name, price);
        product.setFilterInfo(category, null, null, null);
        return product;
    }

    private static String[] seasonNames(List<String> seasons) {
        List<String> names = new ArrayList<>();
        for (String season : seasons) {
            switch (season) {
                case "spring":
                    names.add("봄");
                    break;
                case "summer":
                    names.add("여름");
                    break;
                case "fall":
                    names.add("가을");
                    break;
                case "winter":
                    names.add("겨울");
                    break;
                default:
                    names.add(season);
                    break;
            }
        }
        return names.toArray(new String[0]);
    }

    public static void refreshLikes(Context context) {
        JSONObject liked = likedJson(context);
        for (Map.Entry<String, Product> entry : SERVER_PRODUCTS.entrySet()) {
            entry.getValue().setLiked(liked.has(entry.getKey()));
        }
    }

    public static int catalogRank(Product product) {
        if (product == null || !product.isFromServer()) {
            return Integer.MAX_VALUE;
        }
        synchronized (CATALOG_ORDER) {
            int index = CATALOG_ORDER.indexOf(product.getServerId());
            return index < 0 ? Integer.MAX_VALUE : index;
        }
    }

    public static int bodyRank(Product product) {
        if (product == null || !product.isFromServer()) {
            return Integer.MAX_VALUE;
        }
        synchronized (CATALOG_ORDER) {
            if (BODY_ORDER.isEmpty()) {
                int index = CATALOG_ORDER.indexOf(product.getServerId());
                return index < 0 ? Integer.MAX_VALUE : index;
            }
            int index = BODY_ORDER.indexOf(product.getServerId());
            return index < 0 ? Integer.MAX_VALUE : index;
        }
    }

    public static boolean hasCatalog() {
        synchronized (CATALOG_ORDER) {
            return !CATALOG_ORDER.isEmpty();
        }
    }

    public static void loadCatalog(Context context, Runnable onDone) {
        if (catalogLoading) {
            if (onDone != null) {
                CATALOG_WAITERS.add(onDone);
            }
            return;
        }
        if (catalogLoadedAt > 0 && System.currentTimeMillis() - catalogLoadedAt < CATALOG_REFRESH_MILLIS) {
            if (onDone != null) {
                main().post(onDone);
            }
            return;
        }
        catalogLoading = true;
        Context app = context.getApplicationContext();
        loadCatalogPage(app, MODE_GENERAL, new ArrayList<>(), () -> {
            if (!hasBodyInput(app)) {
                synchronized (CATALOG_ORDER) {
                    BODY_ORDER.clear();
                }
                finishLoading(onDone);
                return;
            }
            loadCatalogPage(app, MODE_BODY, new ArrayList<>(), () -> finishLoading(onDone));
        });
    }

    private static void finishLoading(Runnable onDone) {
        catalogLoading = false;
        if (onDone != null) {
            onDone.run();
        }
        List<Runnable> waiters = new ArrayList<>(CATALOG_WAITERS);
        CATALOG_WAITERS.clear();
        for (Runnable waiter : waiters) {
            waiter.run();
        }
    }

    public static boolean isCatalogLoading() {
        return catalogLoading;
    }

    private static void loadCatalogPage(Context context, String mode, List<String> shown, Runnable onDone) {
        JSONObject body = new JSONObject();
        try {
            putUserId(context, body);
            body.put("mode", mode);
            body.put("page", 0);
            body.put("size", CATALOG_PAGE_SIZE);
            body.put("shown", new JSONArray(shown));
            if (MODE_BODY.equals(mode)) {
                JSONObject input = bodyInput(context);
                if (input != null) {
                    for (Iterator<String> keys = input.keys(); keys.hasNext(); ) {
                        String key = keys.next();
                        body.put(key, input.get(key));
                    }
                }
            }
        } catch (JSONException e) {
            finishCatalog(mode, null, onDone);
            return;
        }

        post("/api/feed/scroll", body, new Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                try {
                    Map<String, String> reasons = new LinkedHashMap<>();
                    for (Product product : SERVER_PRODUCTS.values()) {
                        reasons.put(product.getServerId(), product.getReason());
                    }
                    FeedPage page = parsePage(context, result);
                    for (Product product : page.items) {
                        String before = reasons.get(product.getServerId());
                        if (before != null && !before.isEmpty()) {
                            product.setServerInfo(product.getServerId(), before);
                        }
                        if (!shown.contains(product.getServerId())) {
                            shown.add(product.getServerId());
                        }
                    }
                    if (page.hasMore && !page.items.isEmpty()) {
                        loadCatalogPage(context, mode, shown, onDone);
                        return;
                    }
                    finishCatalog(mode, shown, onDone);
                } catch (JSONException e) {
                    finishCatalog(mode, shown.isEmpty() ? null : shown, onDone);
                }
            }

            @Override
            public void onError(int code, String message) {
                finishCatalog(mode, shown.isEmpty() ? null : shown, onDone);
            }
        });
    }

    private static void finishCatalog(String mode, List<String> order, Runnable onDone) {
        if (order != null) {
            synchronized (CATALOG_ORDER) {
                List<String> target = MODE_BODY.equals(mode) ? BODY_ORDER : CATALOG_ORDER;
                target.clear();
                target.addAll(order);
            }
            if (MODE_GENERAL.equals(mode)) {
                catalogLoadedAt = System.currentTimeMillis();
            }
        } else if (MODE_BODY.equals(mode)) {
            synchronized (CATALOG_ORDER) {
                BODY_ORDER.clear();
            }
        }
        if (onDone != null) {
            onDone.run();
        }
    }

    public static void invalidateCatalog() {
        catalogLoadedAt = 0L;
    }

    /** 서버 clothing_type → 앱 상단 메뉴 이름 */
    private static String categoryName(String clothingType) {

        switch (clothingType) {
            case "top":
                return "상의";
            case "outer":
                return "아우터";
            case "pants":
                return "바지";
            case "skirt":
                return "스커트";
            case "dress":
                return "원피스";
            default:
                return "기타";
        }
    }

    // =========================
    // 설문 결과 화면: 서버 체형 진단
    // =========================

    /** 서버(A 파트) 체형 진단 결과. 체형 채점은 서버 한 곳에서만 한다 (앱에는 채점 코드 없음) */
    public static class Diagnosis {
        public final String primary;   // S / W / N
        public final float ratioS;
        public final float ratioW;
        public final float ratioN;
        public final boolean mixed;    // 1·2위 차이가 작아 두 체형 특징이 섞임
        public final String notice;    // 치수를 못 써서 설문만으로 진단했을 때 안내 (없으면 빈 문자열)

        Diagnosis(String primary, float s, float w, float n, boolean mixed, String notice) {
            this.primary = primary;
            this.ratioS = s;
            this.ratioW = w;
            this.ratioN = n;
            this.mixed = mixed;
            this.notice = notice;
        }
    }

    /**
     * POST /api/diagnose — 설문 답(+ 있으면 카메라 치수)으로 체형을 진단한다. 서버에 저장하지는 않는다.
     * 홈 추천(/api/feed/scroll)과 같은 계산이라 결과 화면과 추천 체형이 어긋나지 않는다.
     */
    public static void diagnose(
            Context context,
            int[] answers,
            JSONObject measurements,
            Callback<Diagnosis> callback
    ) {
        JSONObject body = new JSONObject();

        try {
            body.put("answers", answersJson(answers));

            if (measurements != null) {
                body.put("measurements", measurements);
            }
        } catch (JSONException e) {
            callback.onError(0, MSG_REQUEST_FAIL);
            return;
        }

        post("/api/diagnose", body, new Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                JSONObject ratios = result.optJSONObject("ratios");
                String primary = result.optString("primary", "");

                if (ratios == null || primary.isEmpty()) {
                    callback.onError(0, MSG_READ_FAIL);
                    return;
                }

                callback.onSuccess(new Diagnosis(
                        primary,
                        (float) ratios.optDouble("S", 0),
                        (float) ratios.optDouble("W", 0),
                        (float) ratios.optDouble("N", 0),
                        result.optBoolean("is_mixed", false),
                        result.optString("notice", "")
                ));
            }

            @Override
            public void onError(int code, String message) {
                callback.onError(code, userMessage(code, message));
            }
        });
    }

    // =========================
    // 찜 (서버 상품)
    // =========================

    /**
     * 하트를 누른 뒤 부른다 (product.isLiked()가 바뀐 상태).
     * 서버 상품이면 찜 상태를 기기에 저장하고, 찜하면 like, 찜을 풀면 unlike를 보낸다.
     * 서버는 같은 상품의 찜을 한 번만 세고, unlike가 오면 그 찜을 지워 취향 점수를 되돌린다.
     * DummyData 상품이면 아무것도 하지 않는다 (기존 동작 그대로).
     */
    public static void saveLike(Context context, Product product) {

        if (product == null || !product.isFromServer()) {
            return;
        }

        JSONObject liked = likedJson(context);

        try {
            if (product.isLiked()) {
                JSONObject info = new JSONObject();
                info.put("name", product.getName());
                info.put("brand", product.getBrand());
                info.put("price", product.getPrice());
                info.put("category", product.getCategory());
                liked.put(product.getServerId(), info);
            } else {
                liked.remove(product.getServerId());
            }
        } catch (JSONException e) {
            return;
        }

        saveLikedJson(context, liked);

        sendEvent(context, product, product.isLiked() ? "like" : "unlike");
    }

    /** 찜 탭용으로 저장해 둔 상품 정보를 지금 값으로 바꾼다 (찜한 상품만) */
    private static void refreshLikedInfo(Context context, Product product) {

        JSONObject liked = likedJson(context);

        if (!liked.has(product.getServerId())) {
            return;
        }

        try {
            JSONObject info = new JSONObject();
            info.put("name", product.getName());
            info.put("brand", product.getBrand());
            info.put("price", product.getPrice());
            info.put("category", product.getCategory());
            liked.put(product.getServerId(), info);
        } catch (JSONException e) {
            return;
        }

        saveLikedJson(context, liked);
    }

    /** 찜한 서버 상품 목록 (찜 탭용). 홈에서 아직 안 불러온 상품은 저장해 둔 정보로 만든다 */
    public static List<Product> likedServerProducts(Context context) {

        JSONObject liked = likedJson(context);
        List<Product> result = new ArrayList<>();

        for (Iterator<String> it = liked.keys(); it.hasNext(); ) {
            String serverId = it.next();
            Product product = SERVER_PRODUCTS.get(serverId);

            if (product == null) {
                JSONObject info = liked.optJSONObject(serverId);

                if (info == null) {
                    continue;
                }

                product = rememberServerProduct(
                        serverId,
                        info.optString("brand"),
                        info.optString("name"),
                        info.optInt("price", 0),
                        info.optString("category")
                );
                product.setLiked(true);
            }

            if (product.isLiked()) {
                result.add(product);
            }
        }

        return result;
    }

    /** 상세 화면용: 홈·찜 탭에서 본 서버 상품 (없으면 null) */
    public static Product serverProduct(String serverId) {
        return serverId == null ? null : SERVER_PRODUCTS.get(serverId);
    }

    public static void forgetAccount(Context context) {
        JSONObject liked = likedJson(context);
        for (Iterator<String> it = liked.keys(); it.hasNext(); ) {
            Product product = SERVER_PRODUCTS.get(it.next());
            if (product != null) {
                product.setLiked(false);
            }
        }
        AccountPrefs.recommend(context).edit()
                .remove(AccountPrefs.key(context, AccountPrefs.RECOMMEND_LIKED))
                .remove(AccountPrefs.key(context, AccountPrefs.RECOMMEND_USER_ID))
                .apply();
        AccountPrefs.survey(context).edit()
                .remove(AccountPrefs.key(context, AccountPrefs.SURVEY_ANSWERS))
                .remove(AccountPrefs.key(context, AccountPrefs.SURVEY_TYPE))
                .remove(AccountPrefs.key(context, AccountPrefs.SURVEY_HEIGHT))
                .remove(AccountPrefs.key(context, AccountPrefs.SURVEY_AT))
                .remove(AccountPrefs.key(context, AccountPrefs.SURVEY_VERSION))
                .apply();
    }

    // 찜 목록은 로그인 계정별로 저장한다 (AccountPrefs)
    private static JSONObject likedJson(Context context) {
        try {
            return new JSONObject(AccountPrefs.recommend(context)
                    .getString(AccountPrefs.key(context, AccountPrefs.RECOMMEND_LIKED), "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    private static void saveLikedJson(Context context, JSONObject liked) {
        AccountPrefs.recommend(context).edit()
                .putString(AccountPrefs.key(context, AccountPrefs.RECOMMEND_LIKED), liked.toString())
                .apply();
    }

    private static JSONObject jsonPref(Context context, String key) {
        try {
            return new JSONObject(prefs(context).getString(key, "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    // =========================
    // 사용자 반응 (click / like / purchase / return)
    // =========================

    /**
     * 반응을 보내고, 서버가 "체형을 다시 진단해 볼까요?"라고 하면 안내를 띄운다.
     * 서버 상품이 아니거나 서버가 꺼져 있으면 조용히 넘어간다 (쇼핑 화면은 그대로 쓸 수 있게).
     * event: click | like | unlike(찜 해제) | purchase | return
     */
    public static void sendEvent(Context context, Product product, String event) {

        if (product == null || !product.isFromServer()) {
            return;
        }

        sendEvent(context, product.getServerId(), event);
    }

    /** 로그인한 사용자만 서버에 사용자 ID를 보낸다. 비회원은 보내지 않아서 서버에 체형·반응이 저장되지 않는다 */
    private static void putUserId(Context context, JSONObject body) throws JSONException {
        if (LoginSession.isLoggedIn(context)) {
            body.put("user_id", userId(context));
        }
    }

    private static void sendEvent(Context context, String serverId, String event) {

        // 비회원은 클릭·찜 기록을 서버에 보내지 않는다
        if (!LoginSession.isLoggedIn(context)) {
            return;
        }

        // 방금 서버에 연결하지 못했으면 잠시 기록을 보내지 않는다 (요청이 쌓여 앱이 느려지지 않게)
        if (RecommendTiming.isOffline(lastConnectFailAt, System.currentTimeMillis())) {
            return;
        }

        Context appContext = context.getApplicationContext();
        JSONObject body = new JSONObject();

        try {
            body.put("user_id", userId(appContext));
            body.put("product_id", serverId);
            body.put("event", event);
        } catch (JSONException e) {
            return;
        }

        post("/api/feed/event", body, EVENT_TIMEOUT_MS, EVENT_IO, new Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                if (result.optBoolean("need_rediagnosis", false)) {
                    showRediagNoticeOnce(appContext, result.optString("message"));
                }
            }

            @Override
            public void onError(int code, String message) {
                // 반응 기록이 실패해도 화면 동작에는 영향이 없다
            }
        });
    }

    /** 재진단 안내: 한 번 보여 주면 쉬는 기간 동안 다시 띄우지 않는다 */
    private static void showRediagNoticeOnce(Context context, String message) {

        SharedPreferences prefs = prefs(context);
        long now = System.currentTimeMillis();
        long shownAt = prefs.getLong(KEY_REDIAG_SHOWN_AT, 0L);

        if (!RecommendTiming.shouldShowRediagNotice(shownAt, BodyTypeActivity.lastSurveyTime(context), now)) {
            return;
        }

        prefs.edit().putLong(KEY_REDIAG_SHOWN_AT, now).apply();
        Toast.makeText(context, message, Toast.LENGTH_LONG).show();
    }

    // =========================
    // 구매·반품 (주문 화면이 부른다)
    // =========================

    /**
     * 주문을 마쳤을 때 부른다. 이번에 주문한 서버 상품(serverIds)마다 purchase를 보내고,
     * 나중에 반품할 때 쓰려고 주문번호와 상품 id를 기기에 저장한다.
     * 장바구니에 있어도 이번에 주문하지 않은 상품은 보내지 않는다 (OrderActivity가 주문한 줄만 넘긴다).
     */
    public static void recordPurchase(Context context, String orderNo, List<String> serverIds) {

        JSONArray ids = new JSONArray();

        for (String serverId : serverIds) {
            if (serverId != null && !serverId.isEmpty()) {
                ids.put(serverId);
                sendEvent(context, serverId, "purchase");
            }
        }

        if (ids.length() == 0 || orderNo == null) {
            return;
        }

        JSONObject orders = jsonPref(context, KEY_ORDER_PRODUCTS);

        try {
            orders.put(orderNo, ids);
        } catch (JSONException e) {
            return;
        }

        prefs(context).edit().putString(KEY_ORDER_PRODUCTS, orders.toString()).apply();
    }

    /** 탈퇴: 지워지는 주문들의 "주문번호별 서버 상품" 기록을 지운다 */
    public static void forgetOrders(Context context, List<String> orderNos) {

        JSONObject orders = jsonPref(context, KEY_ORDER_PRODUCTS);

        for (String orderNo : orderNos) {
            orders.remove(orderNo);
        }

        prefs(context).edit().putString(KEY_ORDER_PRODUCTS, orders.toString()).apply();
    }

    /** 반품을 신청했을 때 부른다. 그 주문의 서버 상품마다 return을 보낸다 */
    public static void recordReturn(Context context, String orderNo) {

        JSONArray ids = orderNo == null ? null
                : jsonPref(context, KEY_ORDER_PRODUCTS).optJSONArray(orderNo);

        if (ids == null) {
            return;
        }

        for (int i = 0; i < ids.length(); i++) {
            sendEvent(context, ids.optString(i), "return");
        }
    }

    // =========================
    // 사용자 구분
    // =========================

    /**
     * 로그인 계정(로그인 전이면 guest)마다 한 번 만든 아이디. 같은 아이디면 서버가 찜·클릭 기록을 이어서 쓴다.
     * [여기에 DB 입력] 로그인 회원번호가 생기면 그 값으로 바꾼다.
     */
    public static String userId(Context context) {

        SharedPreferences prefs = AccountPrefs.recommend(context);
        String key = AccountPrefs.key(context, AccountPrefs.RECOMMEND_USER_ID);
        String id = prefs.getString(key, "");

        if (id.isEmpty()) {
            id = "app-" + UUID.randomUUID();
            prefs.edit().putString(key, id).apply();
        }

        return id;
    }

    // =========================
    // 이메일 인증 (서버 email_verify.py: 인증 메일 → 메일 속 링크 클릭 → 인증확인)
    // =========================

    /** 인증 메일을 보낸다. 성공하면 인증 요청 번호(request_id) */
    public static void sendEmailVerification(String email, Callback<String> callback) {
        JSONObject body = new JSONObject();
        try {
            body.put("email", email);
        } catch (JSONException e) {
            callback.onError(0, "이메일을 보낼 수 없어요");
            return;
        }
        // 메일 서버를 거치느라 오래 걸릴 수 있어 넉넉히 기다린다
        post("/api/email/send", body, 20000, EVENT_IO, new Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                callback.onSuccess(result.optString("request_id"));
            }

            @Override
            public void onError(int code, String message) {
                callback.onError(code, code == 0 ? MSG_CONNECT_FAIL : message);
            }
        });
    }

    /**
     * 이메일 @ 뒤 도메인이 실제로 있는지 서버가 확인한다 (회원가입 이메일용, 메일은 보내지 않는다).
     * 없는 도메인이면 onError(400, 안내 문구). 서버에 연결을 못 하면 onError(0, …)
     */
    public static void checkEmailDomain(String email, Callback<Boolean> callback) {
        JSONObject body = new JSONObject();
        try {
            body.put("email", email);
        } catch (JSONException e) {
            callback.onError(0, "이메일을 확인할 수 없어요");
            return;
        }
        post("/api/email/check", body, TIMEOUT_MS, EVENT_IO, new Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                callback.onSuccess(true);
            }

            @Override
            public void onError(int code, String message) {
                callback.onError(code, message);
            }
        });
    }

    /** 메일 속 링크를 눌렀는지 확인한다. 눌렀으면 true */
    public static void checkEmailVerification(String requestId, Callback<Boolean> callback) {
        JSONObject body = new JSONObject();
        try {
            body.put("request_id", requestId);
        } catch (JSONException e) {
            callback.onError(0, "인증 요청을 확인할 수 없어요");
            return;
        }
        post("/api/email/status", body, TIMEOUT_MS, EVENT_IO, new Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                callback.onSuccess(result.optBoolean("verified"));
            }

            @Override
            public void onError(int code, String message) {
                callback.onError(code, code == 0 ? MSG_CONNECT_FAIL : message);
            }
        });
    }

    // =========================
    // HTTP (백그라운드 스레드에서 보내고, 결과는 메인 스레드로)
    // =========================

    private static void post(String path, JSONObject body, Callback<JSONObject> callback) {
        post(path, body, TIMEOUT_MS, FEED_IO, callback);
    }

    private static void post(String path, JSONObject body, int timeoutMs, Callback<JSONObject> callback) {
        post(path, body, timeoutMs, FEED_IO, callback);
    }

    private static void post(
            String path,
            JSONObject body,
            int timeoutMs,
            ExecutorService line,
            Callback<JSONObject> callback
    ) {

        line.execute(() -> {
            HttpURLConnection connection = null;
            int httpCode = 0;   // 서버가 답했는지 (0 = 아직 답이 없음)

            try {
                connection = (HttpURLConnection) new URL(BASE_URL + path).openConnection();
                connection.setConnectTimeout(timeoutMs);
                connection.setReadTimeout(timeoutMs);
                connection.setRequestMethod("POST");
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setDoOutput(true);

                try (OutputStream out = connection.getOutputStream()) {
                    out.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }

                int code = connection.getResponseCode();
                httpCode = code;
                lastConnectFailAt = 0L;   // 서버가 답했다 (오류 코드여도 연결은 됨)
                InputStream stream = code < 400
                        ? connection.getInputStream()
                        : connection.getErrorStream();

                JSONObject json = new JSONObject(readAll(stream));

                if (code < 400) {
                    main().post(() -> callback.onSuccess(json));
                } else {
                    // 서버 오류는 {"ok": false, "error": "..."} 모양
                    String message = json.optString("error", MSG_SERVER_ERROR);
                    main().post(() -> callback.onError(code, message));
                }

            } catch (IOException | JSONException e) {
                if (httpCode > 0 && e instanceof JSONException) {
                    // 서버는 답했는데 JSON이 아니다 (프록시 오류 화면 등): 연결 문제로 보이지 않게 따로 알린다
                    final int answered = httpCode >= 400 ? httpCode : 502;
                    main().post(() -> callback.onError(answered, "일시적인 문제가 생겼어요. 잠시 후 다시 시도해 주세요."));
                } else {
                    if (e instanceof IOException) {
                        lastConnectFailAt = System.currentTimeMillis();
                    }
                    main().post(() -> callback.onError(0, MSG_CONNECT_FAIL));
                }
            } catch (RuntimeException e) {
                // 예상 못 한 오류도 콜백을 부른다 (안 부르면 홈 피드가 "불러오는 중"에서 멈춘다)
                main().post(() -> callback.onError(0, MSG_CONNECT_FAIL));
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        });
    }

    private static String readAll(InputStream stream) throws IOException {

        if (stream == null) {
            return "{}";
        }

        try (InputStream in = stream) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;

            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }

            return out.toString(StandardCharsets.UTF_8.name());
        }
    }
}
