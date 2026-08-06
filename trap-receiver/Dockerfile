FROM debian:bookworm-slim
RUN apt-get update \
    && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends snmptrapd snmp curl ca-certificates \
    && rm -rf /var/lib/apt/lists/*
COPY snmptrapd.conf /etc/snmp/snmptrapd.conf
COPY mibs/SNMP-TRAP-DEMO-MIB.txt /usr/share/snmp/mibs/SNMP-TRAP-DEMO-MIB.txt
COPY --chmod=755 scripts/forward-trap.sh /usr/local/bin/forward-trap.sh
# イメージ作成時に MIB の構文と通知名から数値 OID への変換を検証する。
RUN MIBS=SNMP-TRAP-DEMO-MIB snmptranslate -M /usr/share/snmp/mibs -m SNMP-TRAP-DEMO-MIB \
    -On SNMP-TRAP-DEMO-MIB::deviceErrorTrap \
    | grep -qx '.1.3.6.1.4.1.99999.0.3'
ENV MIBDIRS=/usr/share/snmp/mibs \
    MIBS=SNMP-TRAP-DEMO-MIB
EXPOSE 162/udp
CMD ["snmptrapd", "-f", "-Lo", "-On", "-C", "-c", "/etc/snmp/snmptrapd.conf"]
