package com.example.simulator;

import java.time.LocalDateTime;
import java.util.UUID;

/** SNMP Trap に格納する最小限のイベント情報。 */
public record TrapEvent(
        UUID eventId,
        String deviceId,
        String deviceName,
        String eventType,
        String severity,
        double temperature,
        String message,
        LocalDateTime eventTime) {
}
