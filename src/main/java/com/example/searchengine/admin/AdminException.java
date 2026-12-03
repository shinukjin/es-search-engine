package com.example.searchengine.admin;

import org.springframework.http.HttpStatus;

/** 관리 API에서 화면에 보여줄 한글 메시지와 상태 코드를 함께 전달한다. */
public class AdminException extends RuntimeException {

    private final HttpStatus status;

    public AdminException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
