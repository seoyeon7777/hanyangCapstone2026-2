package com.example.capstone.data;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 앱이 화면에 보여 주는 상품 목록. 추천 서버에서 받은 상품이 여기에 쌓인다.
 * (앱에 넣어 두었던 사진 없는 기본 상품 40개는 11/26에 지웠다. 클래스 이름은 그대로 둔다)
 */
public class DummyData {

    private static final List<Product> PRODUCTS = new CopyOnWriteArrayList<>();

    public static List<Product> getProducts() {
        return PRODUCTS;
    }

    /** 로그인·로그아웃으로 계정이 바뀔 때: 메모리의 찜 표시를 모두 끈다 (계정별 찜은 다시 불러온다) */
    public static void clearLikes() {
        for (Product product : PRODUCTS) {
            product.setLiked(false);
        }
    }

    /** 체크한 상품들의 옵션. 한 개면 "L / NAVY", 여러 개면 "이름: L / NAVY, 이름: M / BLACK" */
    public static String orderedOptionText(List<Product> ordered) {
        if (ordered.size() == 1) {
            return ordered.get(0).getOptionLabel();
        }

        StringBuilder text = new StringBuilder();

        for (Product product : ordered) {
            String option = product.getOptionLabel();

            if (option.isEmpty()) {
                continue;
            }

            if (text.length() > 0) {
                text.append(", ");
            }

            text.append(product.getName()).append(": ").append(option);
        }

        return text.toString();
    }

    public static Product getProductById(int id) {
        for (Product product : PRODUCTS) {
            if (product.getId() == id) {
                return product;
            }
        }
        return null;
    }

    public static void addServerProduct(Product product) {
        if (product != null && !PRODUCTS.contains(product)) {
            PRODUCTS.add(product);
        }
    }

    /** 신상 여부는 서버가 알려 준 값(is_new)을 따른다 */
    public static boolean isNew(Product product) {
        return product != null && product.isFromServer() && product.isNewArrival();
    }
}
