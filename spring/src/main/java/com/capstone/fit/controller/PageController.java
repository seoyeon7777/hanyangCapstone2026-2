package com.capstone.fit.controller;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import com.capstone.fit.config.RecConfig;
import com.capstone.fit.domain.Body;
import com.capstone.fit.domain.Product;
import com.capstone.fit.domain.Scored;
import com.capstone.fit.service.DiagnosisService;
import com.capstone.fit.service.FeedService;
import com.capstone.fit.service.ProductCatalog;
import com.capstone.fit.service.RecommendService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 웹 화면 (Controller → Thymeleaf View).
 * 홈의 추천 목록은 화면이 REST API(/api/feed, /api/feed/scroll)를 불러 채운다.
 */
@Controller
public class PageController {

    private final DiagnosisService diagnosis;
    private final FeedService feed;
    private final RecommendService store;
    private final ProductCatalog catalog;
    private final ScreenMapper screen;
    private final WebUser webUser;

    public PageController(DiagnosisService diagnosis, FeedService feed, RecommendService store,
                          ProductCatalog catalog, ScreenMapper screen, WebUser webUser) {
        this.diagnosis = diagnosis;
        this.feed = feed;
        this.store = store;
        this.catalog = catalog;
        this.screen = screen;
        this.webUser = webUser;
    }

    /** 모든 화면 공통: 방문자 아이디와 지금 체형 */
    private RecommendService.UserState common(Model model, HttpServletRequest req, HttpServletResponse res) {
        String userId = webUser.id(req, res);
        store.ensureUser(userId);
        RecommendService.UserState user = store.user(userId);
        model.addAttribute("userId", userId);
        model.addAttribute("body", user.body());
        model.addAttribute("typeName", user.body() == null ? null : RecConfig.TYPE_NAMES.get(user.body().primary()));
        model.addAttribute("season", FeedApiController.currentSeason());
        model.addAttribute("seasonName", RecConfig.SEASON_NAMES.get(FeedApiController.currentSeason()));
        model.addAttribute("likedJson", toJson(store.likedIds(userId)));
        return user;
    }

    @GetMapping("/")
    public String home(Model model, HttpServletRequest req, HttpServletResponse res) {
        common(model, req, res);
        return "home";
    }

    @GetMapping("/survey")
    public String survey(Model model, HttpServletRequest req, HttpServletResponse res) {
        common(model, req, res);
        model.addAttribute("questions", DiagnosisService.SURVEY15);
        model.addAttribute("minAnswers", DiagnosisService.SURVEY_MIN);
        return "survey";
    }

    /** 설문 제출 → 서버가 진단(A) → 체형 저장 → 결과 화면 */
    @PostMapping("/survey")
    public String submitSurvey(@RequestParam Map<String, String> form, Model model,
                               HttpServletRequest req, HttpServletResponse res) {
        RecommendService.UserState user = common(model, req, res);
        Map<String, Object> answers = new LinkedHashMap<>();
        answers.put("version", 2);
        for (DiagnosisService.Question q : DiagnosisService.SURVEY15) {
            String v = form.get(q.key());
            if (v != null && !v.isBlank()) {
                answers.put(q.key(), v.trim());
            }
        }
        DiagnosisService.Diagnosis d;
        try {
            d = diagnosis.classify(answers);
        } catch (DiagnosisService.InputException e) {
            model.addAttribute("questions", DiagnosisService.SURVEY15);
            model.addAttribute("minAnswers", DiagnosisService.SURVEY_MIN);
            model.addAttribute("error", "1번부터 차례로, 최소 " + DiagnosisService.SURVEY_MIN + "번 문항까지 답해 주세요.");
            model.addAttribute("answers", answers);
            return "survey";
        }
        Body body = d.toBody();
        String json = store.answersJson(answers);
        String userId = (String) model.getAttribute("userId");
        if (RecommendService.bodyChanged(user, body, json)) {
            store.saveBody(userId, body, json);
        }
        req.getSession().setAttribute("lastDiagnosis", d);
        req.getSession().setAttribute("lastAnswered", answers.size() - 1);
        return "redirect:/result";
    }

    @GetMapping("/result")
    public String result(Model model, HttpServletRequest req, HttpServletResponse res) {
        RecommendService.UserState user = common(model, req, res);
        Object d = req.getSession().getAttribute("lastDiagnosis");
        if (user.body() == null) {
            return "redirect:/survey";
        }
        List<Map<String, Object>> bars = new ArrayList<>();
        for (String t : RecConfig.TYPES) {
            Map<String, Object> bar = new LinkedHashMap<>();
            bar.put("type", t);
            bar.put("name", RecConfig.TYPE_NAMES.get(t));
            bar.put("pct", Math.round(user.body().r(t) * 1000) / 10.0);
            bars.add(bar);
        }
        model.addAttribute("bars", bars);
        model.addAttribute("diagnosis", d);
        model.addAttribute("answered", req.getSession().getAttribute("lastAnswered"));
        model.addAttribute("secondName", d instanceof DiagnosisService.Diagnosis dd
                ? RecConfig.TYPE_NAMES.get(dd.secondary()) : null);
        return "result";
    }

    /** 상품 상세. 열면 click 반응을 남긴다 (취향 학습) */
    @GetMapping("/products/{id}")
    public String product(@PathVariable String id, Model model, HttpServletRequest req, HttpServletResponse res) {
        RecommendService.UserState user = common(model, req, res);
        Product p = catalog.find(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        String userId = (String) model.getAttribute("userId");
        store.addEvent(userId, p, "click");
        Map<String, Double> pref = store.user(userId).pref();
        Scored scored = user.body() != null ? feed.finalScore(user.body(), p, pref, FeedApiController.currentSeason())
                : feed.generalScore(p, pref, FeedApiController.currentSeason());
        model.addAttribute("p", screen.item(scored));
        model.addAttribute("liked", store.likedIds(userId).contains(id));
        model.addAttribute("typeLabel", typeLabel(p.getClothingType()));
        return "product";
    }

    @GetMapping("/likes")
    public String likes(Model model, HttpServletRequest req, HttpServletResponse res) {
        RecommendService.UserState user = common(model, req, res);
        String userId = (String) model.getAttribute("userId");
        List<Map<String, Object>> items = new ArrayList<>();
        for (String id : store.likedIds(userId)) {
            catalog.find(id).ifPresent(p -> items.add(screen.item(user.body() != null
                    ? feed.finalScore(user.body(), p, user.pref(), FeedApiController.currentSeason())
                    : feed.generalScore(p, user.pref(), FeedApiController.currentSeason()))));
        }
        model.addAttribute("items", items);
        return "likes";
    }

    private static String toJson(List<String> ids) {
        try {
            return JSON.writeValueAsString(ids);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            return "[]";
        }
    }

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper();

    static String typeLabel(String clothingType) {
        return switch (clothingType) {
            case "top" -> "상의";
            case "outer" -> "아우터";
            case "pants" -> "바지";
            case "skirt" -> "스커트";
            case "dress" -> "원피스";
            default -> "하의";
        };
    }
}
