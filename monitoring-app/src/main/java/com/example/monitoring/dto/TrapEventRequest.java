package com.example.monitoring.dto;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** snmptrapd から受信する JSON の入力項目を表す。 */
public record TrapEventRequest(
        @NotBlank String trapOid,
        @NotBlank String trapName,
        @NotBlank String deviceId,
        @NotBlank String deviceName,
        @NotBlank String eventType,
        @NotBlank String severity,
        @NotNull Double temperature,
        @NotBlank String message,
        @NotNull LocalDateTime eventTime) {
}
