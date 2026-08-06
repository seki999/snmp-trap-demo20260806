package com.example.monitoring.controller;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** 入力エラーと DB エラーだけを扱う簡単な例外処理。 */
@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> validationError(MethodArgumentNotValidException exception) {
        String field = exception.getBindingResult().getFieldErrors().isEmpty()
                ? "request" : exception.getBindingResult().getFieldErrors().getFirst().getField();
        log.warn("Trap の入力エラー: field={}", field);
        return Map.of("error", "必須項目が不足しています", "field", field);
    }

    @ExceptionHandler(DataAccessException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Map<String, String> databaseError(DataAccessException exception) {
        log.error("Trap のデータベースエラー", exception);
        return Map.of("error", "データベースへの保存に失敗しました");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    @ResponseStatus(HttpStatus.OK)
    public Map<String, String> duplicateEvent(DataIntegrityViolationException exception) {
        log.info("同時受信した重複 Trap を一意制約で破棄しました");
        return Map.of("result", "duplicate-ignored");
    }
}
