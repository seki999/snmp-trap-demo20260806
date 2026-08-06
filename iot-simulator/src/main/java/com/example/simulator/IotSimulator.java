package com.example.simulator;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

import org.snmp4j.CommunityTarget;
import org.snmp4j.PDU;
import org.snmp4j.Snmp;
import org.snmp4j.TransportMapping;
import org.snmp4j.mp.SnmpConstants;
import org.snmp4j.smi.Address;
import org.snmp4j.smi.GenericAddress;
import org.snmp4j.smi.OID;
import org.snmp4j.smi.OctetString;
import org.snmp4j.smi.TimeTicks;
import org.snmp4j.smi.UdpAddress;
import org.snmp4j.smi.VariableBinding;
import org.snmp4j.transport.DefaultUdpTransportMapping;

/** コマンド引数に対応する SNMP v2c Trap を1件送信する。 */
public final class IotSimulator {
    private static final String ENTERPRISE = "1.3.6.1.4.1.99999";
    private static final Map<String, EventTemplate> EVENTS = Map.of(
            "normal", new EventTemplate("NORMAL", "INFO", 24.5, "Device is operating normally"),
            "temperature-high", new EventTemplate("TEMPERATURE_HIGH", "WARNING", 85.5,
                    "Temperature exceeded threshold"),
            "device-error", new EventTemplate("DEVICE_ERROR", "CRITICAL", 0.0, "Device communication error"));

    private IotSimulator() {
    }

    public static void main(String[] args) {
        if (args.length != 1 || !EVENTS.containsKey(args[0].toLowerCase(Locale.ROOT))) {
            System.err.println("使用方法: java -jar iot-simulator.jar normal|temperature-high|device-error");
            System.exit(2);
        }

        String host = env("SNMP_HOST", "snmptrapd");
        int port = Integer.parseInt(env("SNMP_PORT", "162"));
        String community = env("SNMP_COMMUNITY", "public");
        EventTemplate selected = EVENTS.get(args[0].toLowerCase(Locale.ROOT));
        TrapEvent event = new TrapEvent("iot-001", "Temperature Sensor", selected.eventType(),
                selected.severity(), selected.temperature(), selected.message(), LocalDateTime.now());

        System.out.printf("Trap の送信開始: 送信先=%s:%d, イベント種別=%s%n", host, port, event.eventType());
        try {
            send(host, port, community, event);
            System.out.println("Trap の送信成功");
        } catch (Exception exception) {
            System.err.println("Trap の送信失敗: " + exception.getMessage());
            System.exit(1);
        }
    }

    static void send(String host, int port, String community, TrapEvent event) throws IOException {
        Address address = GenericAddress.parse("udp:" + host + "/" + port);
        CommunityTarget<Address> target = new CommunityTarget<>();
        target.setAddress(address);
        target.setCommunity(new OctetString(community));
        target.setVersion(SnmpConstants.version2c);
        // 応答のない Trap を再送すると重複保存になるため、自動再送は行わない。
        target.setRetries(0);
        target.setTimeout(3000);

        PDU pdu = new PDU();
        pdu.setType(PDU.NOTIFICATION);
        pdu.add(new VariableBinding(SnmpConstants.sysUpTime, new TimeTicks(0)));
        pdu.add(new VariableBinding(SnmpConstants.snmpTrapOID, new OID(trapOidFor(event.eventType()))));
        addText(pdu, 1, event.deviceId());
        addText(pdu, 2, event.deviceName());
        addText(pdu, 3, event.eventType());
        addText(pdu, 4, event.severity());
        addText(pdu, 5, Double.toString(event.temperature()));
        addText(pdu, 6, event.message());
        addText(pdu, 7, event.eventTime().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));

        // Trap は応答を待たないため、send が例外なく完了したことを送信成功とする。
        try (TransportMapping<UdpAddress> transport = new DefaultUdpTransportMapping();
             Snmp snmp = new Snmp(transport)) {
            transport.listen();
            snmp.send(pdu, target);
        }
    }

    private static void addText(PDU pdu, int field, String value) {
        pdu.add(new VariableBinding(new OID(ENTERPRISE + ".1." + field), new OctetString(value)));
    }

    /** イベント種別を MIB で定義した通知 OID に変換する。 */
    static String trapOidFor(String eventType) {
        return switch (eventType) {
            case "NORMAL" -> ENTERPRISE + ".0.1";
            case "TEMPERATURE_HIGH" -> ENTERPRISE + ".0.2";
            case "DEVICE_ERROR" -> ENTERPRISE + ".0.3";
            default -> throw new IllegalArgumentException("未対応のイベント種別: " + eventType);
        };
    }

    private static String env(String name, String defaultValue) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? defaultValue : value;
    }

    private record EventTemplate(String eventType, String severity, double temperature, String message) {
    }
}
