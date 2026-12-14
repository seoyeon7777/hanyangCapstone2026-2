package com.capstone.fit;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.capstone.fit.repository.ProductRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.Cookie;

/**
 * REST API·화면 테스트. 메모리 H2 DB에 시연 상품 270개를 넣고 실제 요청을 보낸다.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:fittest;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class FeedApiTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ProductRepository products;

    final ObjectMapper om = new ObjectMapper();

    static final Map<String, Object> ALL_A = new LinkedHashMap<>();

    static {
        ALL_A.put("version", 2);
        for (int i = 1; i <= 15; i++) {
            ALL_A.put("q" + i, 1);
        }
    }

    JsonNode postJson(String url, Object body, int expectStatus) throws Exception {
        MvcResult r = mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body)))
                .andExpect(status().is(expectStatus)).andReturn();
        return om.readTree(r.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    @Test
    void seedsDemoProducts() {
        assertEquals(270, products.count());
    }

    @Test
    void homeFeedWithRatio() throws Exception {
        mvc.perform(get("/api/feed").param("S", "1").param("season", "fall"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.body.primary").value("S"))
                .andExpect(jsonPath("$.body.kind").value("single"))
                .andExpect(jsonPath("$.sections", hasSize(6)))
                .andExpect(jsonPath("$.sections[0].title").value("오늘의 추천"))
                .andExpect(jsonPath("$.sections[0].items", hasSize(10)))
                .andExpect(jsonPath("$.sections[0].items[0].reason").isString())
                .andExpect(jsonPath("$.sections[0].items[0].image_url", containsString("/product-images/")))
                .andExpect(jsonPath("$.sections[5].title").value("추천 코디"))
                .andExpect(jsonPath("$.sections[5].items[0].top.product_id").isString());
    }

    @Test
    void bodyModeNeedsBody() throws Exception {
        JsonNode r = postJson("/api/feed", Map.of("mode", "body"), 400);
        assertFalse(r.get("ok").asBoolean());
        assertTrue(r.get("error").asText().contains("체형"));
        // 토글 OFF는 체형 없이도 된다
        postJson("/api/feed", Map.of("mode", "general"), 200);
    }

    @Test
    void badInputsAre400() throws Exception {
        mvc.perform(post("/api/feed").contentType(MediaType.APPLICATION_JSON).content("{broken"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.ok").value(false));
        postJson("/api/feed", Map.of("body", Map.of("ratio", Map.of("S", -1, "W", 0, "N", 0))), 400);
        postJson("/api/feed", Map.of("mode", "nope"), 400);
        postJson("/api/feed/scroll", Map.of("mode", "general", "size", 0), 400);
        postJson("/api/diagnose", Map.of("answers", Map.of("version", 2, "q1", 1)), 400);
    }

    @Test
    void diagnoseAllA() throws Exception {
        JsonNode r = postJson("/api/diagnose", Map.of("answers", ALL_A), 200);
        assertEquals("S", r.get("primary").asText());
        assertFalse(r.get("is_mixed").asBoolean());
        assertEquals(1.0, r.get("ratios").get("S").asDouble(), 1e-12);
    }

    @Test
    void scrollWithShownCoversEverythingOnce() throws Exception {
        String user = "test-scroll";
        List<String> shown = new ArrayList<>();
        int total = -1;
        for (int guard = 0; guard < 100; guard++) {
            Map<String, Object> req = new LinkedHashMap<>();
            req.put("user_id", user);
            req.put("answers", ALL_A);
            req.put("size", 25);
            req.put("shown", shown);
            JsonNode r = postJson("/api/feed/scroll", req, 200);
            total = r.get("total").asInt();
            r.get("items").forEach(x -> shown.add(x.get("product_id").asText()));
            // 중간에 찜을 해서 취향이 바뀌어도 이미 본 상품은 다시 나오지 않아야 한다
            if (guard == 1) {
                postJson("/api/feed/event", Map.of("user_id", user, "product_id", shown.get(3), "event", "like"), 200);
            }
            if (!r.get("has_more").asBoolean()) {
                break;
            }
        }
        Set<String> unique = new HashSet<>(shown);
        assertEquals(shown.size(), unique.size(), "겹침 없음");
        assertEquals(total, shown.size(), "빠짐 없음");
    }

    @Test
    void likeCountsOnceAndUnlikeRestores() throws Exception {
        String user = "test-like";
        postJson("/api/feed", Map.of("user_id", user, "mode", "general"), 200);
        JsonNode first = postJson("/api/feed/event", Map.of("user_id", user, "product_id", "P001", "event", "like"), 200);
        JsonNode again = postJson("/api/feed/event", Map.of("user_id", user, "product_id", "P001", "event", "like"), 200);
        assertEquals(first.get("pref"), again.get("pref"), "같은 상품 찜은 한 번만");
        assertTrue(first.get("pref").size() > 0);
        JsonNode undone = postJson("/api/feed/event", Map.of("user_id", user, "product_id", "P001", "event", "unlike"), 200);
        assertEquals(0, undone.get("pref").size(), "찜 해제 → 찜 전 취향");
        JsonNode bad = postJson("/api/feed/event", Map.of("user_id", user, "product_id", "P001", "event", "dance"), 400);
        assertTrue(bad.get("error").asText().contains("알 수 없는 반응"));
        postJson("/api/feed/event", Map.of("user_id", "nobody", "product_id", "P001", "event", "like"), 400);
    }

    @Test
    void rediagnosisNoticeAfterManyMismatches() throws Exception {
        String user = "test-rediag";
        postJson("/api/feed", Map.of("user_id", user, "answers", ALL_A), 200);
        // 스트레이트가 피해야 할 태그(fit:over)가 붙은 상품만 골라 찜
        List<String> overs = products.findAll().stream().filter(p -> p.getTags().contains("fit:over"))
                .map(p -> p.getProductId()).limit(10).toList();
        JsonNode last = null;
        for (String id : overs) {
            last = postJson("/api/feed/event", Map.of("user_id", user, "product_id", id, "event", "like"), 200);
        }
        assertTrue(last.get("need_rediagnosis").asBoolean());
        assertTrue(last.get("message").asText().contains("다시 진단"));
    }

    @Test
    void productImages() throws Exception {
        String name = products.findById("P001").orElseThrow().getImageFile();
        mvc.perform(get("/product-images/" + name)).andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_JPEG));
        mvc.perform(get("/product-images/not-listed.jpg")).andExpect(status().isNotFound());
    }

    @Test
    void webPagesAndSurveyFlow() throws Exception {
        MockHttpSession session = new MockHttpSession();
        MvcResult home = mvc.perform(get("/").session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("취향 저격 추천"))).andReturn();
        Cookie uid = home.getResponse().getCookie("fit_uid");
        mvc.perform(get("/survey").cookie(uid).session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("몸 전체의 실루엣은?")));
        // 6문항만 답하면 다시 설문 화면
        var few = post("/survey").cookie(uid).session(session);
        for (int i = 1; i <= 6; i++) {
            few = few.param("q" + i, "3");
        }
        mvc.perform(few).andExpect(status().isOk()).andExpect(content().string(containsString("최소 7번")));
        // 15문항 모두 C → 내추럴
        var all = post("/survey").cookie(uid).session(session);
        for (int i = 1; i <= 15; i++) {
            all = all.param("q" + i, "3");
        }
        mvc.perform(all).andExpect(redirectedUrl("/result"));
        mvc.perform(get("/result").cookie(uid).session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("내추럴")));
        mvc.perform(get("/").cookie(uid).session(session))
                .andExpect(content().string(containsString("내추럴 체형 맞춤 추천")));
        mvc.perform(get("/products/P001").cookie(uid).session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("왜 추천했나요")));
        mvc.perform(get("/likes").cookie(uid).session(session)).andExpect(status().isOk());
        mvc.perform(get("/products/NOPE").cookie(uid).session(session)).andExpect(status().isNotFound());
    }
}
