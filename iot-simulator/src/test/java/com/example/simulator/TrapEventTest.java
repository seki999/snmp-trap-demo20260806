package com.example.simulator;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class TrapEventTest {
    @Test
    void retainsEventValues() {
        // Simulator が OID に割り当てる値を欠落なく保持することを確認する。
        TrapEvent event = new TrapEvent(UUID.fromString("11111111-1111-1111-1111-111111111111"),
                "iot-001", "Sensor", "NORMAL", "INFO", 24.5, "ok",
                LocalDateTime.of(2026, 8, 6, 13, 0));
        assertEquals(UUID.fromString("11111111-1111-1111-1111-111111111111"), event.eventId());
        assertEquals("iot-001", event.deviceId());
        assertEquals(24.5, event.temperature());
    }

    @Test
    void mapsEachEventTypeToNotificationOid() {
        // MIB の通知定義と Simulator の通知 OID が一致することを確認する。
        assertEquals("1.3.6.1.4.1.99999.0.1", IotSimulator.trapOidFor("NORMAL"));
        assertEquals("1.3.6.1.4.1.99999.0.2", IotSimulator.trapOidFor("TEMPERATURE_HIGH"));
        assertEquals("1.3.6.1.4.1.99999.0.3", IotSimulator.trapOidFor("DEVICE_ERROR"));
    }
}
