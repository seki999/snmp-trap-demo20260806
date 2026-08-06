package com.example.simulator;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.snmp4j.PDU;
import org.snmp4j.ScopedPDU;
import org.snmp4j.Snmp;
import org.snmp4j.TransportMapping;
import org.snmp4j.UserTarget;
import org.snmp4j.event.ResponseEvent;
import org.snmp4j.mp.SnmpConstants;
import org.snmp4j.security.AuthHMAC192SHA256;
import org.snmp4j.security.PrivAES128;
import org.snmp4j.security.SecurityLevel;
import org.snmp4j.security.SecurityModels;
import org.snmp4j.security.SecurityProtocols;
import org.snmp4j.security.USM;
import org.snmp4j.security.UsmUser;
import org.snmp4j.smi.Address;
import org.snmp4j.smi.GenericAddress;
import org.snmp4j.smi.OID;
import org.snmp4j.smi.OctetString;
import org.snmp4j.smi.TimeTicks;
import org.snmp4j.smi.UdpAddress;
import org.snmp4j.smi.VariableBinding;
import org.snmp4j.transport.DefaultUdpTransportMapping;

/** コマンド引数に対応する SNMPv3 authPriv Trap または Inform を1件送信する。 */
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

        String host = requiredEnv("SNMP_HOST");
        int port = Integer.parseInt(env("SNMP_PORT", "162"));
        String version = env("SNMP_VERSION", "3");
        if (!"3".equals(version)) {
            throw new IllegalArgumentException("本番構成は SNMPv3 のみ許可します: SNMP_VERSION=" + version);
        }
        String notificationType = env("SNMP_NOTIFICATION_TYPE", "inform").toLowerCase(Locale.ROOT);
        if (!notificationType.equals("inform") && !notificationType.equals("trap")) {
            throw new IllegalArgumentException("SNMP_NOTIFICATION_TYPE は inform または trap を指定してください");
        }

        String securityName = env("SNMPV3_SECURITY_NAME", "trap-ingest");
        String engineId = requiredEnv("SNMPV3_ENGINE_ID");
        String authPassphrase = readSecret(env("SNMPV3_AUTH_FILE", "/run/secrets/snmpv3_auth_passphrase"));
        String privPassphrase = readSecret(env("SNMPV3_PRIV_FILE", "/run/secrets/snmpv3_priv_passphrase"));
        EventTemplate selected = EVENTS.get(args[0].toLowerCase(Locale.ROOT));
        TrapEvent event = new TrapEvent(UUID.randomUUID(), "iot-001", "Temperature Sensor", selected.eventType(),
                selected.severity(), selected.temperature(), selected.message(), LocalDateTime.now());

        System.out.printf("通知の送信開始: 送信先=%s:%d, SNMPv3 authPriv, 種別=%s, eventId=%s, eventType=%s%n",
                host, port, notificationType.toUpperCase(Locale.ROOT), event.eventId(), event.eventType());
        try {
            send(host, port, securityName, authPassphrase, privPassphrase, engineId, notificationType, event);
            System.out.println(notificationType.equals("inform") ? "Inform 応答確認成功" : "Trap の送信成功");
        } catch (Exception exception) {
            System.err.println("通知の送信失敗: " + exception.getMessage());
            System.exit(1);
        }
    }

    static void send(String host, int port, String securityName, String authPassphrase, String privPassphrase,
            String engineId, String notificationType, TrapEvent event) throws IOException {
        Address address = GenericAddress.parse("udp:" + host + "/" + port);
        OctetString securityNameValue = new OctetString(securityName);
        OctetString localEngineId = new OctetString(parseEngineId(engineId));

        SecurityProtocols.getInstance().addDefaultProtocols();
        USM usm = new USM(SecurityProtocols.getInstance(), localEngineId, 0);
        SecurityModels.getInstance().addSecurityModel(usm);
        usm.addUser(securityNameValue, new UsmUser(securityNameValue, AuthHMAC192SHA256.ID,
                new OctetString(authPassphrase), PrivAES128.ID, new OctetString(privPassphrase)));

        UserTarget<Address> target = new UserTarget<>();
        target.setAddress(address);
        target.setVersion(SnmpConstants.version3);
        target.setSecurityName(securityNameValue);
        target.setSecurityLevel(SecurityLevel.AUTH_PRIV);
        target.setRetries(notificationType.equals("inform") ? 2 : 0);
        target.setTimeout(5000);

        ScopedPDU pdu = new ScopedPDU();
        pdu.setType(notificationType.equals("inform") ? PDU.INFORM : PDU.NOTIFICATION);
        pdu.add(new VariableBinding(SnmpConstants.sysUpTime, new TimeTicks(0)));
        pdu.add(new VariableBinding(SnmpConstants.snmpTrapOID, new OID(trapOidFor(event.eventType()))));
        addText(pdu, 1, event.deviceId());
        addText(pdu, 2, event.deviceName());
        addText(pdu, 3, event.eventType());
        addText(pdu, 4, event.severity());
        addText(pdu, 5, Double.toString(event.temperature()));
        addText(pdu, 6, event.message());
        addText(pdu, 7, event.eventTime().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        addText(pdu, 8, event.eventId().toString());

        try (TransportMapping<UdpAddress> transport = new DefaultUdpTransportMapping();
             Snmp snmp = new Snmp(transport)) {
            transport.listen();
            ResponseEvent<?> response = snmp.send(pdu, target);
            if (notificationType.equals("inform") && (response == null || response.getResponse() == null)) {
                throw new IOException("Inform 応答がタイムアウトしました");
            }
            if (notificationType.equals("inform") && response.getResponse().getType() != PDU.RESPONSE) {
                throw new IOException("Inform 応答ではなく SNMP Report を受信しました: "
                        + response.getResponse());
            }
            if (notificationType.equals("inform") && response.getResponse().getErrorStatus() != PDU.noError) {
                throw new IOException("Inform 応答エラー: " + response.getResponse().getErrorStatusText());
            }
        }
    }

    private static byte[] parseEngineId(String engineId) {
        String normalized = engineId.startsWith("0x") ? engineId.substring(2) : engineId;
        if (normalized.length() < 10 || normalized.length() % 2 != 0 || !normalized.matches("[0-9A-Fa-f]+")) {
            throw new IllegalArgumentException("SNMPV3_ENGINE_ID は偶数桁の16進数で指定してください");
        }
        return HexFormat.of().parseHex(normalized);
    }

    private static String readSecret(String path) {
        try {
            String value = Files.readString(Path.of(path)).trim();
            if (value.length() < 16) {
                throw new IllegalArgumentException("Secret は16文字以上必要です: " + path);
            }
            return value;
        } catch (IOException exception) {
            throw new IllegalStateException("Secret を読み込めません: " + path, exception);
        }
    }

    private static void addText(PDU pdu, int field, String value) {
        pdu.add(new VariableBinding(new OID(ENTERPRISE + ".1." + field), new OctetString(value)));
    }

    static String trapOidFor(String eventType) {
        return switch (eventType) {
            case "NORMAL" -> ENTERPRISE + ".0.1";
            case "TEMPERATURE_HIGH" -> ENTERPRISE + ".0.2";
            case "DEVICE_ERROR" -> ENTERPRISE + ".0.3";
            default -> throw new IllegalArgumentException("未対応のイベント種別: " + eventType);
        };
    }

    private static String requiredEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("必須環境変数がありません: " + name);
        }
        return value;
    }

    private static String env(String name, String defaultValue) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? defaultValue : value;
    }

    private record EventTemplate(String eventType, String severity, double temperature, String message) {
    }
}
