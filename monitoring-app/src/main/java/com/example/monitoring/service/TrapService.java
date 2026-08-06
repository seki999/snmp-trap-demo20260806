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
    public boolean save(TrapEventRequest request) {
        if (repository.existsByEventId(request.eventId())) {
            log.info("重複 Trap を破棄: eventId={}, receiverNode={}", request.eventId(), request.receiverNode());
            return false;
        }
        TrapEvent event = new TrapEvent(request.eventId(), request.receiverNode(), request.trapOid(), request.trapName(),
                request.deviceId(), request.deviceName(), request.eventType(),
                request.severity(), request.temperature(), request.message(), request.eventTime(), LocalDateTime.now());
        repository.save(event);
        log.info("Trap の保存成功: eventId={}, receiverNode={}, trapName={}, deviceId={}, eventType={}",
                request.eventId(), request.receiverNode(), request.trapName(), request.deviceId(), request.eventType());
        return true;
    }

    @Transactional(readOnly = true)
    public List<TrapEvent> findAll() {
        return repository.findAllByOrderByReceivedTimeDesc();
    }
}
