FROM debian:bookworm-slim
RUN apt-get update \
    && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends snmptrapd snmp curl ca-certificates \
    && rm -rf /var/lib/apt/lists/*
COPY snmptrapd.conf /etc/snmp/snmptrapd.conf
COPY mibs/SNMP-TRAP-DEMO-MIB.txt /usr/share/snmp/mibs/SNMP-TRAP-DEMO-MIB.txt
COPY --chmod=755 scripts/forward-trap.sh /usr/local/bin/forward-trap.sh
COPY --chmod=755 scripts/validate-dictionary.sh /usr/local/bin/validate-dictionary.sh
COPY dictionary/ /etc/snmp-trap-demo/dictionary/
ENV MIBDIRS=/usr/share/snmp/mibs \
    MIBS=SNMP-TRAP-DEMO-MIB \
    TRAP_DICTIONARY=/etc/snmp-trap-demo/dictionary/trap-definitions.tsv \
    VARBIND_DICTIONARY=/etc/snmp-trap-demo/dictionary/varbind-definitions.tsv
# イメージ作成時に辞書の形式・重複と、全 OID の MIB 整合性を検証する。
RUN validate-dictionary.sh
EXPOSE 162/udp
CMD ["snmptrapd", "-f", "-Lo", "-On", "-C", "-c", "/etc/snmp/snmptrapd.conf"]
