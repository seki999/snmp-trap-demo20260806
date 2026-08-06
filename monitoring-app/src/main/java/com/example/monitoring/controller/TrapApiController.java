package com.example.monitoring.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.monitoring.dto.TrapEventRequest;
import com.example.monitoring.service.TrapService;

import jakarta.validation.Valid;

/** snmptrapd から JSON を受け取る最小 REST API。 */
@RestController
@RequestMapping("/api/traps")
public class TrapApiController {
    private static final Logger log = LoggerFactory.getLogger(TrapApiController.class);
    private final TrapService service;

    public TrapApiController(TrapService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<Void> create(@Valid @RequestBody TrapEventRequest request) {
        log.info("Trap API の受信: eventId={}, receiverNode={}, deviceId={}, eventType={}",
                request.eventId(), request.receiverNode(), request.deviceId(), request.eventType());
        boolean created = service.save(request);
        return ResponseEntity.status(created ? HttpStatus.CREATED : HttpStatus.OK).build();
    }
}
