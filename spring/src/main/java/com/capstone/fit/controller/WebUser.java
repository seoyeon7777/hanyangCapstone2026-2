package com.capstone.fit.controller;

import java.util.UUID;

import org.springframework.stereotype.Component;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 웹 방문자 아이디. 로그인 기능은 없어서 브라우저마다 "web-…" 아이디를 쿠키(1년)에 둔다.
 * 같은 브라우저로 다시 오면 체형·찜 기록이 이어진다.
 */
@Component
public class WebUser {

    static final String COOKIE = "fit_uid";

    public String id(HttpServletRequest request, HttpServletResponse response) {
        Object cached = request.getAttribute(COOKIE);
        if (cached instanceof String s) {
            return s;
        }
        if (request.getCookies() != null) {
            for (Cookie c : request.getCookies()) {
                if (COOKIE.equals(c.getName()) && c.getValue().matches("web-[0-9a-f-]{36}")) {
                    request.setAttribute(COOKIE, c.getValue());
                    return c.getValue();
                }
            }
        }
        String id = "web-" + UUID.randomUUID();
        Cookie cookie = new Cookie(COOKIE, id);
        cookie.setPath("/");
        cookie.setMaxAge(60 * 60 * 24 * 365);
        cookie.setHttpOnly(true);
        response.addCookie(cookie);
        request.setAttribute(COOKIE, id);
        return id;
    }
}
