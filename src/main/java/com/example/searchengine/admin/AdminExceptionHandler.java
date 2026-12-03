package com.example.searchengine.admin;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = {
        AdminApiController.class,
        com.example.searchengine.index.IndexController.class
})
public class AdminExceptionHandler {

    @ExceptionHandler(AdminException.class)
    public ResponseEntity<Map<String, String>> handle(AdminException e) {
        return ResponseEntity.status(e.getStatus()).body(Map.of("message", e.getMessage()));
    }
}
