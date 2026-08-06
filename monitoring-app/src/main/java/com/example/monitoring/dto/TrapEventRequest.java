package com.example.monitoring.dto;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** snmptrapd から受信する JSON の入力項目を表す。 */
public record TrapEventRequest(
        @NotBlank @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$") String eventId,
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9_.-]{1,64}$") String receiverNode,
        @NotBlank @Pattern(regexp = "^[0-9]+(?:\\.[0-9]+)+$") @Size(max = 128) String trapOid,
        @NotBlank @Pattern(regexp = "^[A-Za-z][A-Za-z0-9]{0,127}$") String trapName,
        @NotBlank @Size(max = 64) String deviceId,
        @NotBlank @Size(max = 128) String deviceName,
        @NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{0,63}$") String eventType,
        @NotBlank @Pattern(regexp = "^(INFO|WARNING|CRITICAL)$") String severity,
        @NotNull Double temperature,
        @NotBlank @Size(max = 512) String message,
        @NotNull LocalDateTime eventTime) {
}
