package com.example.capstone.ui;

import android.app.Activity;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.ViewFlipper;

import com.example.capstone.R;
import com.example.capstone.data.DataCredit;
import com.example.capstone.data.DummyData;
import com.example.capstone.data.Product;
import com.example.capstone.data.ProductImages;
import com.example.capstone.data.RecommendApi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 홈 프로모션 배너 3장. 글자는 앱에 있고, 사진은 서버 상품 목록에서 조건에 맞는 것을 골라 받아 온다
 * (사진을 앱에 넣지 않는다). ETRI 상품은 이용 조건(자르기·편집 금지) 때문에 배너에 쓰지 않는다.
 * 없는 할인·행사는 적지 않는다.
 */
public final class HomeBanner {

    /** 사진을 확대할 때 위에서 잘라 내는 비율 (0이면 윗부분, 0.5면 가운데를 보여 준다) */
    private static final float TOP_BIAS = 0.10f;

    private static final int OUTER = 0;
    private static final int NEW = 1;
    private static final int KNIT = 2;

    /** 상품 파일의 banner 값 (배너 순서와 같다) */
    private static final String[] SLOTS = {"outer", "new", "knit"};

    private static final String[][] TEXTS = {
            {"AUTUMN OUTER", "가을 아우터\n모아보기", "아우터 보러 가기"},
            {"NEW ARRIVALS", "새로 들어온\n상품을 만나 보세요", "신상 보러 가기"},
            {"KNIT SEASON", "포근한 니트\n모아보기", "니트 보러 가기"},
    };

    private HomeBanner() {
    }

    public static void setup(Activity activity, ViewFlipper banner, Runnable showNewTab) {
        banner.removeAllViews();
        for (int i = 0; i < TEXTS.length; i++) {
            View slide = LayoutInflater.from(activity).inflate(R.layout.view_banner_slide, banner, false);
            ((TextView) slide.findViewById(R.id.textBannerLabel)).setText(TEXTS[i][0]);
            ((TextView) slide.findViewById(R.id.textBannerTitle)).setText(TEXTS[i][1]);
            ((TextView) slide.findViewById(R.id.textBannerButton)).setText(TEXTS[i][2]);
            ((TextView) slide.findViewById(R.id.textBannerPage)).setText((i + 1) + " / " + TEXTS.length);
            final int kind = i;
            slide.setContentDescription(TEXTS[i][2]);
            slide.setOnClickListener(v -> {
                if (kind == OUTER) {
                    activity.startActivity(new Intent(activity, CategoryActivity.class)
                            .putExtra(CategoryActivity.EXTRA_CATEGORY, "아우터"));
                } else if (kind == NEW) {
                    showNewTab.run();
                } else {
                    activity.startActivity(new Intent(activity, CategoryActivity.class)
                            .putExtra(CategoryActivity.EXTRA_CATEGORY, "상의")
                            .putExtra(CategoryActivity.EXTRA_SUBCATEGORY, "니트"));
                }
            });
            banner.addView(slide);
        }
        showPhotos(banner);
    }

    /** 상품 목록을 받은 뒤에 부른다. 목록이 없으면 진한 배경에 글자만 보인다 */
    public static void showPhotos(ViewFlipper banner) {
        List<Product> candidates = new ArrayList<>();
        for (Product product : DummyData.getProducts()) {
            if (product.getImageUrl() != null && product.getImageUrl().startsWith("http")
                    && !DataCredit.SOURCE_ETRI.equals(product.getDataSource())
                    && RecommendApi.catalogRank(product) != Integer.MAX_VALUE) {
                candidates.add(product);
            }
        }
        Collections.sort(candidates,
                (a, b) -> Integer.compare(RecommendApi.catalogRank(a), RecommendApi.catalogRank(b)));

        List<Product> used = new ArrayList<>();
        for (int kind = 0; kind < banner.getChildCount(); kind++) {
            Product picked = pick(candidates, used, kind);
            if (picked == null) {
                continue;
            }
            used.add(picked);
            ImageView image = banner.getChildAt(kind).findViewById(R.id.imgBanner);
            ProductImages.fill(image, picked.getImageUrl(), TOP_BIAS);
        }
    }

    private static Product pick(List<Product> candidates, List<Product> used, int kind) {
        // 상품 파일에서 정한 사진이 있으면 그것을 쓴다 (인기 순서가 바뀌어도 같은 사진)
        for (Product product : candidates) {
            if (SLOTS[kind].equals(product.getBannerSlot())) {
                return product;
            }
        }
        for (Product product : candidates) {
            if (used.contains(product)) {
                continue;
            }
            boolean matches = kind == OUTER ? "아우터".equals(product.getCategory())
                    : kind == NEW ? DummyData.isNew(product)
                    : "상의".equals(product.getCategory()) && product.getName().contains("니트");
            if (matches) {
                return product;
            }
        }
        return null;
    }
}
