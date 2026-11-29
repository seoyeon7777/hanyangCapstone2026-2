package com.example.capstone;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ViewFlipper;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.capstone.ui.GridColumns;
import com.example.capstone.ui.HomeBanner;
import com.example.capstone.adapter.ProductAdapter;
import com.example.capstone.data.BodyProfileStore;
import com.example.capstone.data.DummyData;
import com.example.capstone.data.Product;
import com.example.capstone.data.RecommendApi;
import com.example.capstone.login.LoginMainActivity;
import com.example.capstone.login.LoginSession;
import com.example.capstone.ui.FilterChip;
import com.example.capstone.ui.AppDialog;
import com.example.capstone.ui.BottomMenu;
import com.example.capstone.ui.CategoryFilterDialog;
import com.example.capstone.ui.FittingActivity;
import com.example.capstone.ui.SearchActivity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private static final int BLACK = Color.rgb(17, 17, 17);
    private static final int GRAY = Color.rgb(150, 150, 150);

    private static final String MENU_ALL = "전체 상품";

    private static final String[] MENUS = {
            "홈", "신상", "베스트"
    };

    private final int[] TAB_IDS = {
            R.id.tabHome,
            R.id.tabNew,
            R.id.tabBest
    };

    private final int[] INDICATOR_IDS = {
            R.id.indicatorHome,
            R.id.indicatorNew,
            R.id.indicatorBest
    };

    private RecyclerView recyclerProducts;
    private NestedScrollView homeScrollView;

    private ViewFlipper homeBanner;
    private View homeRecommendationHeader;
    private View categoryResultHeader;

    private TextView textSelectedCategory;
    private TextView btnHomeFilter;
    private TextView textHomeEmpty;
    private TextView btnRetryCatalog;
    private CharSequence emptyText;

    private ProductAdapter productAdapter;

    private String selectedMenu = "홈";

    private int minPrice = 0;
    private int maxPrice = 0;

    private String selectedColor = "";
    private String selectedStyles = "";

    private String selectedHeight = "";
    private String selectedWeight = "";
    private String selectedBodyType = "";

    private static final int LOAD_MORE_DISTANCE_DP = 600;
    // 스크롤 도중 다음 묶음을 못 받으면 이만큼 쉬었다가 다시 시도한다
    private static final long HOME_RETRY_DELAY_MS = 5000;
    private static final long EXIT_BACK_WINDOW_MS = 2000;

    private SwitchCompat switchBodyMode;
    private TextView textHomeRecTitle;

    private final List<Product> homeProducts = new ArrayList<>();

    private int homePage = 0;
    private boolean homeHasMore = true;
    private boolean homeLoading = false;
    // 다음 묶음을 다시 시도해도 되는 시각 (SystemClock.elapsedRealtime 기준). 0이면 바로
    private long homeRetryAt = 0;
    // 연결 실패 안내를 이미 띄웠는지 (다시 시도할 때마다 토스트가 반복되지 않게)
    private boolean homeErrorShown = false;
    private int homeRequestId = 0;
    // 홈을 불러올 때의 체형 정보 (설문 시각 + 대표 체형). 바뀌면 다시 불러온다
    private String loadedBodyKey = "";
    private boolean bodyModeAvailable = false;
    private long lastBackAt = 0;

    private final CompoundButton.OnCheckedChangeListener modeListener =
            (button, isChecked) -> {
                if (!canUseBodyMode()) {
                    setModeSilently(false);
                    switchBodyMode.jumpDrawablesToCurrentState();
                    showBodyModeGuide();
                    return;
                }
                reloadHomeFeed();
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_main);

        BodyProfileStore.syncActiveProfile(this);

        recyclerProducts = findViewById(R.id.recyclerProducts);
        homeScrollView = findViewById(R.id.homeScrollView);
        homeBanner = findViewById(R.id.homeBanner);
        HomeBanner.setup(this, homeBanner, () -> {
            selectedMenu = "신상";
            resetFilters();
            updateScreen();
            homeScrollView.smoothScrollTo(0, 0);
        });
        homeRecommendationHeader = findViewById(
                R.id.homeRecommendationHeader
        );
        categoryResultHeader = findViewById(
                R.id.categoryResultHeader
        );
        textSelectedCategory = findViewById(
                R.id.textSelectedCategory
        );
        btnHomeFilter = findViewById(R.id.btnHomeFilter);
        textHomeEmpty = findViewById(R.id.textHomeEmpty);
        btnRetryCatalog = findViewById(R.id.btnRetryCatalog);
        emptyText = textHomeEmpty.getText();
        switchBodyMode = findViewById(R.id.switchBodyMode);
        textHomeRecTitle = findViewById(R.id.textHomeRecTitle);

        // 홈 체형 맞춤 토글을 검정색으로 변경
        switchBodyMode.setThumbTintList(
                ColorStateList.valueOf(Color.BLACK)
        );
        switchBodyMode.setTrackTintList(
                ColorStateList.valueOf(Color.LTGRAY)
        );

        syncBodyMode();

        btnRetryCatalog.setOnClickListener(v -> {
            loadCatalog();
            updateProducts();
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (!"홈".equals(selectedMenu)) {
                    showHomeTab();
                    return;
                }
                long now = SystemClock.elapsedRealtime();
                if (lastBackAt > 0 && now - lastBackAt < EXIT_BACK_WINDOW_MS) {
                    finish();
                    return;
                }
                lastBackAt = now;
                Toast.makeText(
                        MainActivity.this,
                        "뒤로 버튼을 한 번 더 누르면 종료돼요",
                        Toast.LENGTH_SHORT
                ).show();
            }
        });

        homeScrollView.setOnScrollChangeListener(
                (NestedScrollView.OnScrollChangeListener)
                        (v, scrollX, scrollY, oldScrollX, oldScrollY) ->
                                loadMoreIfNearBottom()
        );

        recyclerProducts.setLayoutManager(
                new GridLayoutManager(this, GridColumns.get(this))
        );

        GridColumns.bind(findViewById(R.id.btnHomeGrid), recyclerProducts);

        recyclerProducts.setNestedScrollingEnabled(false);

        BottomMenu.setup(
                this,
                BottomMenu.TAB_HOME
        );

        findViewById(R.id.editSearch)
                .setOnClickListener(v -> {
                    startActivity(
                            new Intent(
                                    this,
                                    SearchActivity.class
                            )
                    );
                });

        findViewById(R.id.btnHomeCart)
                .setOnClickListener(v -> BottomMenu.openCart(this));

        // CAPSTONE 로고를 누르면 홈 화면으로 이동
        TextView capstoneLogo = findTextViewByText(
                findViewById(android.R.id.content),
                "Capstone"
        );

        if (capstoneLogo != null) {
            capstoneLogo.setClickable(true);
            capstoneLogo.setFocusable(true);

            capstoneLogo.setOnClickListener(v -> {
                selectedMenu = "홈";
                resetFilters();
                updateScreen();
                homeScrollView.smoothScrollTo(0, 0);
            });
        }

        setupTopMenus();

        btnHomeFilter.setOnClickListener(
                v -> showFilterDialog()
        );

        findViewById(R.id.btnSeeAllProducts)
                .setOnClickListener(v -> {
                    selectedMenu = MENU_ALL;
                    resetFilters();
                    updateScreen();
                    homeScrollView.smoothScrollTo(0, 0);
                });

        updateScreen();
        loadCatalog();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        showHomeTab();
    }

    public void showHomeTab() {
        if (!"홈".equals(selectedMenu)) {
            selectedMenu = "홈";
            resetFilters();
            updateScreen();
        }
        homeScrollView.smoothScrollTo(0, 0);
    }

    private void loadCatalog() {
        RecommendApi.loadCatalog(this, () -> {
            if (!isFinishing()) {
                HomeBanner.showPhotos(homeBanner);
            }
            if (isFinishing() || "홈".equals(selectedMenu)) {
                return;
            }
            updateProducts();
        });
    }

    // XML을 수정하지 않고 Capstone 로고 찾기
    private TextView findTextViewByText(View root, String text) {

        if (root instanceof TextView) {
            TextView textView = (TextView) root;

            if (text.contentEquals(textView.getText())) {
                return textView;
            }
        }

        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;

            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTextViewByText(
                        group.getChildAt(i),
                        text
                );

                if (found != null) {
                    return found;
                }
            }
        }

        return null;
    }

    private void setupTopMenus() {

        for (int i = 0; i < MENUS.length; i++) {

            final String menu = MENUS[i];

            TextView tab = findViewById(TAB_IDS[i]);

            tab.setOnClickListener(v -> {
                selectedMenu = menu;
                resetFilters();
                updateScreen();
                homeScrollView.smoothScrollTo(0, 0);
            });
        }
    }

    private void updateScreen() {
        updateTabStyles();
        updateSections();
        updateProducts();
    }

    private void updateTabStyles() {

        for (int i = 0; i < MENUS.length; i++) {

            boolean selected =
                    MENUS[i].equals(selectedMenu);

            TextView tab = findViewById(TAB_IDS[i]);
            View indicator = findViewById(
                    INDICATOR_IDS[i]
            );

            tab.setTextColor(
                    selected ? BLACK : GRAY
            );

            tab.setTypeface(
                    null,
                    selected
                            ? Typeface.BOLD
                            : Typeface.NORMAL
            );

            indicator.setVisibility(
                    selected
                            ? View.VISIBLE
                            : View.INVISIBLE
            );
        }
    }

    private void updateSections() {

        boolean isHome = "홈".equals(selectedMenu);

        homeBanner.setVisibility(
                isHome ? View.VISIBLE : View.GONE
        );

        homeRecommendationHeader.setVisibility(
                isHome ? View.VISIBLE : View.GONE
        );

        categoryResultHeader.setVisibility(
                isHome ? View.GONE : View.VISIBLE
        );
    }

    /** 필터가 적용 중이면 버튼에 개수를 보여 주고 진하게 표시한다 */
    private void refreshFilterButton() {
        int count = 0;
        if (minPrice > 0 || maxPrice > 0) count++;
        if (selectedColor != null && !selectedColor.isEmpty()) count++;
        if (selectedStyles != null && !selectedStyles.isEmpty()) count++;
        if (selectedHeight != null && !selectedHeight.isEmpty()) count++;
        if (selectedWeight != null && !selectedWeight.isEmpty()) count++;
        if (selectedBodyType != null && !selectedBodyType.isEmpty()) count++;

        btnHomeFilter.setText(count > 0 ? "필터 " + count + "개 적용 중 ›" : "필터 ›");
        btnHomeFilter.setTextColor(count > 0 ? 0xFF111111 : 0xFF333333);
        btnHomeFilter.setBackgroundResource(count > 0
                ? R.drawable.bg_home_filter_button_active : R.drawable.bg_home_filter_button);
        btnHomeFilter.setTypeface(null, count > 0
                ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
    }

    private void updateProducts() {
        refreshFilterButton();

        FilterChip.apply(btnHomeFilter, minPrice > 0
                || maxPrice > 0
                || !selectedColor.isEmpty()
                || !selectedStyles.isEmpty()
                || !selectedHeight.isEmpty()
                || !selectedWeight.isEmpty()
                || !selectedBodyType.isEmpty());

        if ("홈".equals(selectedMenu)) {
            reloadHomeFeed();
            return;
        }

        // 홈을 벗어나면 기다리던 홈 요청은 버린다. 늦게 온 응답이 다른 목록에 "상품이 늘었다"고 알리면
        // RecyclerView가 목록과 맞지 않는다며 앱이 꺼진다. 홈으로 돌아오면 처음부터 다시 불러온다
        homeRequestId++;
        homeLoading = false;

        List<Product> products = new ArrayList<>();

        for (Product product : DummyData.getProducts()) {

            if (MENU_ALL.equals(selectedMenu)
                    && RecommendApi.catalogRank(product) == Integer.MAX_VALUE) {
                continue;
            }

            if ("신상".equals(selectedMenu)
                    && !DummyData.isNew(product)) {
                continue;
            }

            if (!matchesFilters(product)) {
                continue;
            }

            products.add(product);
        }

        if ("신상".equals(selectedMenu)) {
            // 서버 신상은 인기 순서(카탈로그 순위)대로 먼저, 그 뒤에 내장 신상.
            // 서버 상품 번호는 받은 순서라 번호 역순으로 놓으면 인기 순서가 뒤집힌다
            Collections.sort(
                    products,
                    (a, b) -> {
                        if (a.isFromServer() != b.isFromServer()) {
                            return a.isFromServer() ? -1 : 1;
                        }
                        return a.isFromServer()
                                ? Integer.compare(RecommendApi.catalogRank(a), RecommendApi.catalogRank(b))
                                : Integer.compare(b.getId(), a.getId());
                    }
            );
        } else if ("베스트".equals(selectedMenu)) {
            Collections.sort(
                    products,
                    (a, b) -> Integer.compare(
                            RecommendApi.catalogRank(a),
                            RecommendApi.catalogRank(b)
                    )
            );
        } else if (MENU_ALL.equals(selectedMenu)) {
            final boolean bodyMode = switchBodyMode.isChecked();
            Collections.sort(
                    products,
                    (a, b) -> Integer.compare(
                            bodyMode ? RecommendApi.bodyRank(a) : RecommendApi.catalogRank(a),
                            bodyMode ? RecommendApi.bodyRank(b) : RecommendApi.catalogRank(b)
                    )
            );
        }

        productAdapter = new ProductAdapter(products);
        recyclerProducts.setAdapter(productAdapter);

        if (!"홈".equals(selectedMenu)) {
            textSelectedCategory.setText(
                    selectedMenu + "  " +
                            products.size() + "개"
            );
        }

        boolean isEmpty = products.isEmpty();

        boolean catalogMissing = MENU_ALL.equals(selectedMenu)
                && !RecommendApi.hasCatalog();
        boolean catalogLoading = catalogMissing
                && RecommendApi.isCatalogLoading();

        textHomeEmpty.setText(
                catalogMissing ? RecommendApi.MSG_CONNECT_FAIL : emptyText
        );

        textHomeEmpty.setVisibility(
                isEmpty && !catalogLoading ? View.VISIBLE : View.GONE
        );

        btnRetryCatalog.setVisibility(
                catalogMissing && !catalogLoading ? View.VISIBLE : View.GONE
        );

        recyclerProducts.setVisibility(
                isEmpty ? View.GONE : View.VISIBLE
        );
    }

    private boolean matchesFilters(Product product) {

        if (minPrice > 0
                && product.getPrice() < minPrice) {
            return false;
        }

        if (maxPrice > 0
                && product.getPrice() > maxPrice) {
            return false;
        }

        if (!selectedColor.isEmpty()) {

            List<String> colors = product.getColors();

            if (colors == null
                    || !colors.contains(selectedColor)) {
                return false;
            }
        }

        if (!selectedStyles.isEmpty()) {

            List<String> styles = product.getStyles();

            if (styles == null || styles.isEmpty()) {
                return false;
            }

            boolean matched = false;

            for (String selected :
                    selectedStyles.split(",")) {

                if (styles.contains(selected.trim())) {
                    matched = true;
                    break;
                }
            }

            if (!matched) {
                return false;
            }
        }

        return true;
    }

    private void reloadHomeFeed() {

        homeRequestId++;

        homeProducts.clear();
        homePage = 0;
        homeHasMore = true;
        homeLoading = false;
        homeRetryAt = 0;
        homeErrorShown = false;

        loadedBodyKey = RecommendApi.bodyInputKey(this);

        productAdapter = new ProductAdapter(homeProducts);
        recyclerProducts.setAdapter(productAdapter);

        textHomeEmpty.setText(emptyText);
        textHomeEmpty.setVisibility(View.GONE);
        btnRetryCatalog.setVisibility(View.GONE);
        recyclerProducts.setVisibility(View.VISIBLE);

        updateHomeTitle("");

        loadNextHomePage();
    }

    private void loadNextHomePage() {

        if (homeLoading
                || !homeHasMore
                || !"홈".equals(selectedMenu)
                || SystemClock.elapsedRealtime() < homeRetryAt) {
            return;
        }

        homeLoading = true;

        final int requestId = homeRequestId;
        final boolean bodyMode = switchBodyMode.isChecked();

        // 이미 화면에 있는 서버 상품 (서버가 이 순서를 고정하고 그 뒤를 이어 준다)
        List<String> shown = new ArrayList<>();

        for (Product product : homeProducts) {
            if (product.isFromServer()) {
                shown.add(product.getServerId());
            }
        }

        RecommendApi.loadFeed(
                this,
                bodyMode
                        ? RecommendApi.MODE_BODY
                        : RecommendApi.MODE_GENERAL,
                homePage,
                shown,
                new RecommendApi.Callback<RecommendApi.FeedPage>() {

                    @Override
                    public void onSuccess(RecommendApi.FeedPage page) {

                        if (requestId != homeRequestId || isFinishing()) {
                            return;
                        }

                        homeLoading = false;
                        homeRetryAt = 0;
                        homeErrorShown = false;

                        int start = homeProducts.size();
                        homeProducts.addAll(page.items);
                        productAdapter.notifyItemRangeInserted(
                                start,
                                page.items.size()
                        );

                        homePage++;
                        homeHasMore = page.hasMore;

                        updateHomeTitle(page.primary);

                        boolean isEmpty = homeProducts.isEmpty();

                        textHomeEmpty.setVisibility(
                                isEmpty ? View.VISIBLE : View.GONE
                        );

                        homeScrollView.post(
                                MainActivity.this::loadMoreIfNearBottom
                        );
                    }

                    @Override
                    public void onError(int code, String message) {

                        if (requestId != homeRequestId || isFinishing()) {
                            return;
                        }

                        homeLoading = false;

                        // 연결 실패(0)·서버 오류(5xx)만 다시 시도한다. 400 같은 요청 오류는 다시 보내도 같으므로 아래에서 처리
                        boolean retryable = code == 0 || code >= 500;

                        if (!homeProducts.isEmpty() && retryable) {

                            // 스크롤 도중 실패(연결 끊김·DB 잠시 멈춤): 멈추지 않고 잠시 뒤 다시 시도한다
                            homeRetryAt = SystemClock.elapsedRealtime() + HOME_RETRY_DELAY_MS;

                            if (!homeErrorShown) {
                                homeErrorShown = true;
                                Toast.makeText(
                                        MainActivity.this,
                                        RecommendApi.MSG_WAIT,
                                        Toast.LENGTH_LONG
                                ).show();
                            }

                            homeScrollView.postDelayed(
                                    MainActivity.this::loadMoreIfNearBottom,
                                    HOME_RETRY_DELAY_MS
                            );
                            return;
                        }

                        homeHasMore = false;

                        if (code == 400 && bodyMode) {

                            Toast.makeText(
                                    MainActivity.this,
                                    "체형 진단을 하면 골격 맞춤 추천을 볼 수 있어요. 지금은 일반 추천을 보여 드려요",
                                    Toast.LENGTH_LONG
                            ).show();

                            setModeSilently(false);
                            reloadHomeFeed();
                            return;
                        }

                        if (homeProducts.isEmpty()) {

                            // 서버 상품을 못 받으면 연결 실패 안내와 다시 시도 버튼을 보여 준다
                            message = RecommendApi.MSG_CONNECT_FAIL;
                            textHomeEmpty.setText(message);
                            textHomeEmpty.setVisibility(View.VISIBLE);
                            btnRetryCatalog.setVisibility(View.VISIBLE);
                        }

                        Toast.makeText(
                                MainActivity.this,
                                message,
                                Toast.LENGTH_LONG
                        ).show();
                    }
                }
        );
    }

    private void loadMoreIfNearBottom() {

        View content = homeScrollView.getChildAt(0);

        if (content == null) {
            return;
        }

        int remaining = content.getBottom()
                - (homeScrollView.getHeight() + homeScrollView.getScrollY());

        float density = getResources().getDisplayMetrics().density;

        if (remaining < LOAD_MORE_DISTANCE_DP * density) {
            loadNextHomePage();
        }
    }

    private void updateHomeTitle(String primary) {

        if (!switchBodyMode.isChecked()) {
            textHomeRecTitle.setText("취향 저격 추천");
            return;
        }

        String typeName;

        switch (primary) {
            case "S":
                typeName = "스트레이트 ";
                break;
            case "W":
                typeName = "웨이브 ";
                break;
            case "N":
                typeName = "내추럴 ";
                break;
            default:
                typeName = "";
        }

        // 체형 이름이 있으면 "○○ 체형" / "맞춤 추천" 두 줄로
        textHomeRecTitle.setText(typeName.isEmpty()
                ? "체형 맞춤 추천"
                : typeName + "체형\n맞춤 추천");
    }

    private boolean canUseBodyMode() {
        return LoginSession.isLoggedIn(this)
                && RecommendApi.hasDiagnosis(this);
    }

    private void syncBodyMode() {
        bodyModeAvailable = canUseBodyMode();
        setModeSilently(bodyModeAvailable);
        switchBodyMode.setAlpha(bodyModeAvailable ? 1f : 0.4f);
    }

    private void showBodyModeGuide() {
        if (!LoginSession.isLoggedIn(this)) {
            AppDialog.show(this, false, "", "해당 기능은 로그인을 해야 쓸 수 있어요.",
                    "닫기", null,
                    "로그인하러 가기",
                    () -> startActivity(new Intent(this, LoginMainActivity.class)));
            return;
        }
        AppDialog.show(this, false, "", "해당 기능은 체형 진단을 해야 쓸 수 있어요.",
                "닫기", null,
                "체형 진단하러 가기",
                () -> startActivity(new Intent(this, FittingActivity.class)));
    }

    private void setModeSilently(boolean bodyMode) {

        switchBodyMode.setOnCheckedChangeListener(null);
        switchBodyMode.setChecked(bodyMode);
        switchBodyMode.setOnCheckedChangeListener(modeListener);
    }

    private void showFilterDialog() {

        CategoryFilterDialog dialog =
                new CategoryFilterDialog(
                        this,
                        minPrice,
                        maxPrice,
                        selectedColor,
                        selectedStyles,
                        selectedHeight,
                        selectedWeight,
                        selectedBodyType,
                        (min, max, color, styles,
                         height, weight, bodyType) -> {

                            minPrice = min;
                            maxPrice = max;

                            selectedColor = color;
                            selectedStyles = styles;

                            selectedHeight = height;
                            selectedWeight = weight;
                            selectedBodyType = bodyType;

                            updateProducts();
                        }
                );

        dialog.show();
    }

    private void resetFilters() {

        minPrice = 0;
        maxPrice = 0;

        selectedColor = "";
        selectedStyles = "";

        selectedHeight = "";
        selectedWeight = "";
        selectedBodyType = "";
        refreshFilterButton();
    }

    @Override
    protected void onResume() {
        super.onResume();

        GridColumns.bind(findViewById(R.id.btnHomeGrid), recyclerProducts);
        GridColumns.apply(recyclerProducts);

        if (productAdapter != null) {
            productAdapter.notifyDataSetChanged();
        }

        String bodyKey = RecommendApi.bodyInputKey(this);
        boolean bodyChanged = !bodyKey.equals(loadedBodyKey);

        if (!loadedBodyKey.isEmpty() && bodyChanged) {
            RecommendApi.invalidateCatalog();
        }
        loadCatalog();

        if (bodyChanged || canUseBodyMode() != bodyModeAvailable) {

            syncBodyMode();

            if ("홈".equals(selectedMenu)) {
                reloadHomeFeed();
            } else {
                loadedBodyKey = bodyKey;
            }
        }
    }
}
