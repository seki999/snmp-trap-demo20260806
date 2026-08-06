package com.example.simulator;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

class TrapEventTest {
    @Test
    void retainsEventValues() {
        // Simulator が OID に割り当てる値を欠落なく保持することを確認する。
        TrapEvent event = new TrapEvent("iot-001", "Sensor", "NORMAL", "INFO", 24.5, "ok",
                LocalDateTime.of(2026, 8, 6, 13, 0));
        assertEquals("iot-001", event.deviceId());
        assertEquals(24.5, event.temperature());
    }
}

