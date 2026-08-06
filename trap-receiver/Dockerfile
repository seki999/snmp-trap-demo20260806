FROM debian:bookworm-slim
RUN apt-get update \
    && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends snmptrapd curl ca-certificates \
    && rm -rf /var/lib/apt/lists/*
COPY snmptrapd.conf /etc/snmp/snmptrapd.conf
COPY --chmod=755 scripts/forward-trap.sh /usr/local/bin/forward-trap.sh
EXPOSE 162/udp
CMD ["snmptrapd", "-f", "-Lo", "-On", "-C", "-c", "/etc/snmp/snmptrapd.conf"]
