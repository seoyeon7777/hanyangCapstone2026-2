package com.capstone.fit.controller;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.capstone.fit.domain.Outfit;
import com.capstone.fit.domain.Product;
import com.capstone.fit.domain.Scored;
import com.capstone.fit.service.FeedService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 점수 결과 → 화면·앱에 보낼 JSON 모양 (파이썬 feed_api.for_screen).
 * 추천 이유(reason)와 가격·브랜드·사진 주소 같은 표시 정보를 붙인다. 키 이름은 파이썬 API와 같다.
 */
@Component
public class ScreenMapper {

    private final ObjectMapper om = new ObjectMapper();

    public Map<String, Object> item(Scored r) {
        Product p = r.product();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("product_id", p.getProductId());
        m.put("product_name", p.getProductName());
        m.put("clothing_type", p.getClothingType());
        m.put("score", r.score());
        m.put("body", r.body());
        m.put("pref", r.pref());
        m.put("trend", r.trend());
        m.put("excluded", r.excluded());
        m.put("good_tags", r.goodTags());
        m.put("avoid_tags", r.avoidTags());
        m.put("tags", p.getTags());
        m.put("reasons", r.reasons());
        m.put("reason", FeedService.reason(r));
        m.put("price", p.getPrice());
        m.put("brand", p.getBrand());
        m.put("image_url", imageUrl(p));
        m.put("seasons", p.getSeasons());
        m.put("description", p.getDescription());
        m.put("is_new", p.isNewArrival());
        m.put("data_source", p.getDataSource());
        m.put("colors", p.getColors());
        m.put("size_table", sizeTable(p));
        return m;
    }

    public List<Map<String, Object>> items(List<Scored> rows) {
        List<Map<String, Object>> out = new ArrayList<>(rows.size());
        rows.forEach(r -> out.add(item(r)));
        return out;
    }

    public Map<String, Object> outfit(Outfit o) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("top", item(o.top()));
        m.put("bottom", item(o.bottom()));
        m.put("score", o.score());
        m.put("bonus", o.bonus());
        return m;
    }

    /** 요청한 주소를 그대로 써서 사진 주소를 만든다 (localhost·PC IP 어느 쪽으로 접속해도 맞게) */
    public static String imageUrl(Product p) {
        if (p.getImageFile() == null) {
            return null;
        }
        String name = URLEncoder.encode(p.getImageFile(), StandardCharsets.UTF_8).replace("+", "%20");
        return ServletUriComponentsBuilder.fromCurrentContextPath().path("/product-images/").path(name)
                .build(true).toUriString();
    }

    public Object sizeTable(Product p) {
        if (p.getSizeTableJson() == null) {
            return null;
        }
        try {
            return om.readValue(p.getSizeTableJson(), Map.class);
        } catch (JsonProcessingException e) {
            return null;
        }
    }
}
