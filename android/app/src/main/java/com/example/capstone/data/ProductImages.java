package com.example.capstone.data;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ProductImages {

    private static final int TIMEOUT_MS = 8000;
    private static final int MAX_SIDE = 800;
    private static final int BANNER_MAX_SIDE = 1600;   // 배너는 화면 폭 전체로 키우므로 덜 줄인다

    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(
            (int) Math.min(Runtime.getRuntime().maxMemory() / 8 / 1024, 32 * 1024)) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount() / 1024;
        }
    };

    private static final ExecutorService IO = Executors.newFixedThreadPool(3);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private ProductImages() {
    }

    public static int placeholderColor(String category) {
        if (category == null) {
            return 0xFFEEEEEE;
        }
        switch (category) {
            case "상의":
                return 0xFFE9EEF5;
            case "바지":
                return 0xFFE6ECE6;
            case "아우터":
                return 0xFFEFE9E2;
            case "원피스":
                return 0xFFF3E8EE;
            case "스커트":
                return 0xFFF1ECE3;
            default:
                return 0xFFEEEEEE;
        }
    }

    /** 목록·장바구니: 칸을 꽉 채운다. 원본은 그대로이고 화면에서만 가장자리가 가려진다 */
    public static void bind(View frame, TextView label, ImageView image, Product product) {
        // ETRI 이용 조건(사진을 자르지 않는다) 때문에 ETRI 상품은 전체를 보여 준다
        boolean etri = product != null && DataCredit.SOURCE_ETRI.equals(product.getDataSource());
        if (image != null) {
            image.setScaleType(etri ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
        }
        load(frame, label, image, product, null);
    }

    /** 상품 상세: 사진 전체를 화면 폭에 맞추고, 칸 높이를 사진 비율에 맞춘다 */
    public static void bindWhole(View frame, TextView label, ImageView image, Product product) {
        if (image != null) {
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        }
        load(frame, label, image, product, frame);
    }

    private static void load(View frame, TextView label, ImageView image, Product product, View fitFrame) {
        String category = product == null ? "" : product.getCategory();
        if (frame != null) {
            frame.setBackgroundColor(placeholderColor(category));
        }
        if (label != null) {
            label.setText(category == null || category.isEmpty() ? "상품 이미지" : category);
            label.setTextColor(0xFF9A9A9A);
            label.setVisibility(View.VISIBLE);
        }
        if (image == null) {
            return;
        }

        String url = product == null ? "" : product.getImageUrl();
        image.setTag(url);

        if (url == null || url.isEmpty() || !url.startsWith("http")) {
            image.setImageDrawable(null);
            image.setVisibility(View.GONE);
            return;
        }

        Bitmap cached = CACHE.get(url);
        if (cached != null) {
            show(label, image, cached);
            fitHeight(fitFrame, cached);
            return;
        }

        image.setImageDrawable(null);
        image.setVisibility(View.GONE);

        IO.execute(() -> {
            // 기다리는 동안 이 칸이 사라졌거나 다른 상품에 쓰이면 받지 않는다 (지금 화면의 사진이 밀리지 않게)
            if (!url.equals(image.getTag())) {
                return;
            }
            Bitmap bitmap = download(url, MAX_SIDE);
            if (bitmap == null) {
                return;
            }
            CACHE.put(url, bitmap);
            MAIN.post(() -> {
                if (url.equals(image.getTag())) {
                    show(label, image, bitmap);
                    fitHeight(fitFrame, bitmap);
                }
            });
        });
    }

    private static void show(TextView label, ImageView image, Bitmap bitmap) {
        image.setImageBitmap(bitmap);
        image.setVisibility(View.VISIBLE);
        if (label != null) {
            label.setVisibility(View.GONE);
        }
    }

    /** 배너용: 사진을 확대해 칸을 채운다. 위아래가 남으면 위에서 topBias 비율만큼 잘라 보여 준다 (원본은 그대로) */
    public static void fill(ImageView image, String url, float topBias) {
        if (image == null || url == null || url.equals(image.getTag())) {
            return;
        }
        image.setTag(url);
        String key = "banner:" + url;              // 목록용(작게 줄인 것)과 따로 보관한다
        Bitmap cached = CACHE.get(key);
        if (cached != null) {
            applyFill(image, cached, topBias);
            return;
        }
        IO.execute(() -> {
            Bitmap bitmap = download(url, BANNER_MAX_SIDE);
            MAIN.post(() -> {
                if (!url.equals(image.getTag())) {
                    return;
                }
                if (bitmap == null) {
                    image.setTag(null);      // 다음에 다시 받는다
                    return;
                }
                CACHE.put(key, bitmap);
                applyFill(image, bitmap, topBias);
            });
        });
    }

    private static void applyFill(ImageView image, Bitmap bitmap, float topBias) {
        image.setImageBitmap(bitmap);
        Runnable place = () -> {
            int width = image.getWidth();
            int height = image.getHeight();
            if (width == 0 || height == 0) {
                return;
            }
            float scale = Math.max(width / (float) bitmap.getWidth(), height / (float) bitmap.getHeight());
            android.graphics.Matrix matrix = new android.graphics.Matrix();
            matrix.setScale(scale, scale);
            matrix.postTranslate((width - bitmap.getWidth() * scale) / 2f,
                    (height - bitmap.getHeight() * scale) * topBias);
            image.setImageMatrix(matrix);
        };
        // 아직 안 그려진 배너(뒤 장)는 크기가 정해질 때 맞춘다
        image.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> place.run());
        place.run();
    }

    /** 목록에서 빠진 칸의 대기 중인 요청을 취소한다 */
    public static void cancel(ImageView image) {
        if (image != null) {
            image.setTag(null);
        }
    }

    private static void fitHeight(View frame, Bitmap bitmap) {
        if (frame == null || bitmap.getWidth() <= 0) {
            return;
        }
        // 아직 그리기 전이면 화면 폭을 쓴다 (상세의 사진 칸은 화면 폭 전체)
        int width = frame.getWidth() > 0 ? frame.getWidth()
                : frame.getResources().getDisplayMetrics().widthPixels;
        ViewGroup.LayoutParams params = frame.getLayoutParams();
        params.height = Math.round(width * (float) bitmap.getHeight() / bitmap.getWidth());
        frame.setLayoutParams(params);
    }

    private static Bitmap download(String url, int maxSide) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            if (connection.getResponseCode() >= 400) {
                return null;
            }
            byte[] bytes;
            try (InputStream in = connection.getInputStream()) {
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                bytes = out.toByteArray();
            }
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
            int sample = 1;
            while (bounds.outWidth / sample > maxSide || bounds.outHeight / sample > maxSide) {
                sample *= 2;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        } catch (Exception e) {
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
