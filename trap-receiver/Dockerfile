FROM debian:bookworm-slim
RUN apt-get update \
    && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends snmptrapd snmp curl jq ca-certificates \
    && groupadd --gid 10001 snmptrap \
    && useradd --uid 10001 --gid 10001 --no-create-home --shell /usr/sbin/nologin snmptrap \
    && mkdir -p /var/lib/snmp /var/spool/snmp-trap-demo/queue \
    && chown -R 10001:10001 /var/lib/snmp /var/spool/snmp-trap-demo \
    && rm -rf /var/lib/apt/lists/*
COPY snmptrapd.conf /etc/snmp/snmptrapd.conf
COPY mibs/ /opt/snmp/mibs/
COPY --chmod=755 scripts/forward-trap.sh /usr/local/bin/forward-trap.sh
COPY --chmod=755 scripts/validate-dictionary.sh /usr/local/bin/validate-dictionary.sh
COPY --chmod=755 scripts/container-entrypoint.sh /usr/local/bin/container-entrypoint.sh
COPY --chmod=755 scripts/retry-queue.sh /usr/local/bin/retry-queue.sh
COPY --chmod=755 scripts/validate-mib-bundle.sh /usr/local/bin/validate-mib-bundle.sh
COPY dictionary/ /etc/snmp-trap-demo/dictionary/
ENV MIBDIRS=/opt/snmp/mibs:/opt/snmp/mibs/ietf:/opt/snmp/mibs/vendor \
    MIBS=SNMP-TRAP-PRODUCTION-MIB \
    TRAP_DICTIONARY=/etc/snmp-trap-demo/dictionary/trap-definitions.tsv \
    VARBIND_DICTIONARY=/etc/snmp-trap-demo/dictionary/varbind-definitions.tsv
# IETF MIB の固定ハッシュと、全 OID の SMIv2/辞書整合性を検証する。
RUN validate-mib-bundle.sh
EXPOSE 1162/udp
USER 10001:10001
ENTRYPOINT ["/usr/local/bin/container-entrypoint.sh"]
