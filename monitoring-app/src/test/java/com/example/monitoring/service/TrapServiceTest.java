package com.example.monitoring.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.example.monitoring.dto.TrapEventRequest;
import com.example.monitoring.entity.TrapEvent;
import com.example.monitoring.repository.TrapEventRepository;

class TrapServiceTest {
    @Test
    void savesMappedRequest() {
        // DTO が Entity に変換され、Repository へ渡る主要経路を確認する。
        TrapEventRepository repository = mock(TrapEventRepository.class);
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        TrapService service = new TrapService(repository);
        TrapEventRequest request = new TrapEventRequest("1.3.6.1.4.1.99999.0.1", "normalTrap",
                "iot-001", "Sensor", "NORMAL", "INFO", 24.5,
                "ok", LocalDateTime.of(2026, 8, 6, 13, 0));

        TrapEvent saved = service.save(request);

        assertEquals("NORMAL", saved.getEventType());
        assertEquals("normalTrap", saved.getTrapName());
        verify(repository).save(any(TrapEvent.class));
    }
}
