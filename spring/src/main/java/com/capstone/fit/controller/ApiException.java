package com.capstone.fit.controller;

import org.springframework.http.HttpStatus;

/** API 요청 오류. 응답은 {"ok": false, "error": 메시지} (파이썬 서버와 같은 모양) */
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(String message) {
        this(HttpStatus.BAD_REQUEST, message);
    }

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
