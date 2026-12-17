package com.capstone.fit;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.capstone.fit.config.DataSeeder;
import com.capstone.fit.domain.Body;
import com.capstone.fit.domain.Outfit;
import com.capstone.fit.domain.Product;
import com.capstone.fit.domain.Scored;
import com.capstone.fit.service.DiagnosisService;
import com.capstone.fit.service.FeedService;
import com.capstone.fit.service.MatchRules;
import com.capstone.fit.service.MatchingService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 자바 이식이 파이썬 원본과 같은 결과를 내는지 확인한다.
 * 정답 파일(expected.json)은 파이썬 원본으로 만든다: 저장소 맨 위에서 python spring/tools/make_expected.py
 * 진단 4가지 + 체형·토글·계절·취향 조합 28가지 피드에서 점수·순서·추천 이유·코디·홈 섹션이 모두 같아야 한다.
 */
class PythonParityTest {

    static JsonNode expected;
    static List<Product> items;
    static Map<String, Product> byId = new HashMap<>();
    static FeedService feed;
    static DiagnosisService diagnosis = new DiagnosisService();

    @BeforeAll
    static void load() throws Exception {
        ObjectMapper om = new ObjectMapper();
        expected = om.readTree(PythonParityTest.class.getResourceAsStream("/expected.json"));
        items = DataSeeder.readProducts(om.readTree(Files.readString(new com.capstone.fit.config.AppProperties(null, null).itemsFilePath())));
        items.forEach(p -> byId.put(p.getProductId(), p));
        feed = new FeedService(new MatchingService(MatchRules.load(new com.capstone.fit.config.AppProperties(null, null).dataDirPath())));
    }

    static Map<String, Object> answers(JsonNode n) {
        Map<String, Object> m = new LinkedHashMap<>();
        n.fields().forEachRemaining(e -> m.put(e.getKey(), e.getValue().asInt()));
        return m;
    }

    static Body body(JsonNode n) {
        Map<String, Double> ratio = new HashMap<>();
        n.path("ratio").fields().forEachRemaining(e -> ratio.put(e.getKey(), e.getValue().asDouble()));
        return new Body(ratio, n.path("kind").asText(), n.path("primary").asText());
    }

    static List<FeedService.History> history(JsonNode n) {
        List<FeedService.History> out = new ArrayList<>();
        n.forEach(x -> out.add(new FeedService.History(byId.get(x.get(0).asText()), x.get(1).asText())));
        return out;
    }

    @Test
    void diagnosisMatchesPython() {
        for (JsonNode c : expected.path("diagnose")) {
            DiagnosisService.Diagnosis d = diagnosis.classify(answers(c.path("answers")));
            String name = c.path("name").asText();
            assertEquals(c.path("primary").asText(), d.primary(), name);
            assertEquals(c.path("secondary").asText(), d.secondary(), name);
            assertEquals(c.path("is_mixed").asBoolean(), d.isMixed(), name);
            assertEquals(c.path("confidence").asDouble(), d.confidence(), 1e-12, name);
            for (String t : List.of("S", "W", "N")) {
                assertEquals(c.path("ratios").path(t).asDouble(), d.ratios().get(t), 1e-12, name + " " + t);
            }
        }
    }

    @Test
    void prefFromHistoryMatchesPython() {
        Map<String, Double> pref = FeedService.prefFromHistory(history(expected.path("history")));
        Map<String, Double> want = new HashMap<>();
        expected.path("pref").fields().forEachRemaining(e -> want.put(e.getKey(), e.getValue().asDouble()));
        assertEquals(want, new HashMap<>(pref));
    }

    @Test
    void feedsMatchPython() {
        Map<String, Double> pref = FeedService.prefFromHistory(history(expected.path("history")));
        for (JsonNode f : expected.path("feeds")) {
            String label = f.path("body_name").asText() + "/" + f.path("mode").asText() + "/"
                    + f.path("season").asText() + "/" + f.path("pref_name").asText();
            Body b = body(f.path("body"));
            Map<String, Double> p = "hist".equals(f.path("pref_name").asText()) ? pref : null;
            String mode = f.path("mode").asText();
            String season = f.path("season").asText();
            List<Scored> scored = feed.scoreByMode(mode, b, items, p, season);

            // 스크롤 전체 순서 + 점수 + 추천 이유
            List<Scored> order = feed.feedOrder(scored, List.of());
            assertEquals(f.path("order").size(), order.size(), label + " 개수");
            for (int i = 0; i < order.size(); i++) {
                JsonNode want = f.path("order").get(i);
                assertEquals(want.path("id").asText(), order.get(i).id(), label + " 순서 " + i);
                assertEquals(want.path("score").asDouble(), order.get(i).score(), 0.0, label + " 점수 " + i);
                assertEquals(want.path("reason").asText(), FeedService.reason(order.get(i)), label + " 이유 " + i);
            }

            // 이미 보여 준 옷(shown)을 앞에 고정한 순서
            List<String> shown = new ArrayList<>();
            f.path("shown").forEach(x -> shown.add(x.asText()));
            List<String> wantShown = new ArrayList<>();
            f.path("order_shown").forEach(x -> wantShown.add(x.asText()));
            assertEquals(wantShown, feed.feedOrder(scored, shown).stream().map(Scored::id).toList(), label + " shown");

            // 추천 코디
            List<Outfit> outfits = feed.outfits(scored, b, mode, 3);
            assertEquals(f.path("outfits").size(), outfits.size(), label + " 코디 수");
            for (int i = 0; i < outfits.size(); i++) {
                JsonNode want = f.path("outfits").get(i);
                assertEquals(want.path("top").asText(), outfits.get(i).top().id(), label + " 코디 상의 " + i);
                assertEquals(want.path("bottom").asText(), outfits.get(i).bottom().id(), label + " 코디 하의 " + i);
                assertEquals(want.path("score").asDouble(), outfits.get(i).score(), 0.0, label + " 코디 점수 " + i);
                assertEquals(want.path("bonus").asDouble(), outfits.get(i).bonus(), 0.0, label + " 코디 보정 " + i);
            }

            // 홈 섹션
            List<FeedService.Section> sections = feed.homeFeed(b, items, p, season, mode);
            assertEquals(f.path("sections").size(), sections.size(), label + " 섹션 수");
            for (int i = 0; i < sections.size(); i++) {
                JsonNode want = f.path("sections").get(i);
                FeedService.Section s = sections.get(i);
                assertEquals(want.path("title").asText(), s.title(), label);
                List<String> ids = s.outfits() != null
                        ? s.outfits().stream().map(o -> o.top().id() + "+" + o.bottom().id()).toList()
                        : s.items().stream().map(Scored::id).toList();
                List<String> wantIds = new ArrayList<>();
                want.path("ids").forEach(x -> wantIds.add(x.asText()));
                assertEquals(wantIds, ids, label + " " + s.title());
            }
        }
    }

    @Test
    void rediagnosisMatchesPython() {
        Map<String, Body> bodies = new HashMap<>();
        for (JsonNode c : expected.path("diagnose")) {
            bodies.put(c.path("name").asText(), diagnosis.classify(answers(c.path("answers"))).toBody());
        }
        for (JsonNode r : expected.path("rediagnosis")) {
            boolean got = feed.needRediagnosis(history(r.path("history")), bodies.get(r.path("body_name").asText()));
            assertEquals(r.path("result").asBoolean(), got, r.path("body_name").asText());
        }
    }
}
