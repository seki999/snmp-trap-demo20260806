package com.example.monitoring.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.monitoring.entity.TrapEvent;

/** Trap の保存と受信日時降順の取得を担う。 */
public interface TrapEventRepository extends JpaRepository<TrapEvent, Long> {
    List<TrapEvent> findAllByOrderByReceivedTimeDesc();
    boolean existsByEventId(String eventId);
}
