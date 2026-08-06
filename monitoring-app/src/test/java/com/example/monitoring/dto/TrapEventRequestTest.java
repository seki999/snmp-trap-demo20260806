package com.example.monitoring.dto;

import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

import jakarta.validation.Validation;

class TrapEventRequestTest {
    @Test
    void rejectsMissingRequiredValues() {
        // 必須値がない JSON 相当の DTO を Bean Validation が拒否することを確認する。
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var violations = factory.getValidator().validate(
                    new TrapEventRequest(null, null, null, null, null, null, null, null, null, null, null));
            assertFalse(violations.isEmpty());
        }
    }
}
