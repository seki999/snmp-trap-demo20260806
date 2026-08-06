package com.example.monitoring.service;

import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.monitoring.dto.TrapEventRequest;
import com.example.monitoring.entity.TrapEvent;
import com.example.monitoring.repository.TrapEventRepository;

/** DTO と Entity の変換、保存、一覧取得をまとめる。 */
@Service
public class TrapService {
    private static final Logger log = LoggerFactory.getLogger(TrapService.class);
    private final TrapEventRepository repository;

    public TrapService(TrapEventRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public TrapEvent save(TrapEventRequest request) {
        TrapEvent event = new TrapEvent(request.trapOid(), request.trapName(), request.deviceId(), request.deviceName(), request.eventType(),
                request.severity(), request.temperature(), request.message(), request.eventTime(), LocalDateTime.now());
        TrapEvent saved = repository.save(event);
        log.info("Trap の保存成功: trapName={}, deviceId={}, eventType={}",
                request.trapName(), request.deviceId(), request.eventType());
        return saved;
    }

    @Transactional(readOnly = true)
    public List<TrapEvent> findAll() {
        return repository.findAllByOrderByReceivedTimeDesc();
    }
}
