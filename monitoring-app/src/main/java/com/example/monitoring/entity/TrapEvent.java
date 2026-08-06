package com.example.monitoring.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Oracle の SNMP_TRAP_EVENT テーブルに保存する Trap レコード。 */
@Entity
@Table(name = "SNMP_TRAP_EVENT")
public class TrapEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "TRAP_OID", nullable = false, length = 128)
    private String trapOid;
    @Column(name = "TRAP_NAME", nullable = false, length = 128)
    private String trapName;
    @Column(name = "DEVICE_ID", nullable = false, length = 64)
    private String deviceId;
    @Column(name = "DEVICE_NAME", nullable = false, length = 128)
    private String deviceName;
    @Column(name = "EVENT_TYPE", nullable = false, length = 64)
    private String eventType;
    @Column(name = "SEVERITY", nullable = false, length = 32)
    private String severity;
    @Column(name = "TEMPERATURE", nullable = false)
    private Double temperature;
    @Column(name = "MESSAGE", nullable = false, length = 512)
    private String message;
    @Column(name = "EVENT_TIME", nullable = false)
    private LocalDateTime eventTime;
    @Column(name = "RECEIVED_TIME", nullable = false)
    private LocalDateTime receivedTime;

    protected TrapEvent() {
        // JPA が Entity を復元するために使用する。
    }

    public TrapEvent(String trapOid, String trapName, String deviceId, String deviceName, String eventType, String severity,
            Double temperature, String message, LocalDateTime eventTime, LocalDateTime receivedTime) {
        this.trapOid = trapOid;
        this.trapName = trapName;
        this.deviceId = deviceId;
        this.deviceName = deviceName;
        this.eventType = eventType;
        this.severity = severity;
        this.temperature = temperature;
        this.message = message;
        this.eventTime = eventTime;
        this.receivedTime = receivedTime;
    }

    public Long getId() { return id; }
    public String getTrapOid() { return trapOid; }
    public String getTrapName() { return trapName; }
    public String getDeviceId() { return deviceId; }
    public String getDeviceName() { return deviceName; }
    public String getEventType() { return eventType; }
    public String getSeverity() { return severity; }
    public Double getTemperature() { return temperature; }
    public String getMessage() { return message; }
    public LocalDateTime getEventTime() { return eventTime; }
    public LocalDateTime getReceivedTime() { return receivedTime; }
}
