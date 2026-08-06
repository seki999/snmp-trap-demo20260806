# Kubernetes 本番配置手順

`production.yaml` は Oracle を外部マネージド DB として接続する2受信ノード・2以上のアプリノード構成である。マニフェスト内の `registry.example.invalid`、ホスト名、StorageClass、LoadBalancer annotation は環境固有値へ置換してから適用する。

## 事前に用意するもの

- 署名・脆弱性検査済みの `monitoring-app` と `trap-receiver` イメージ
- TLS 証明書 Secret `monitoring-app-tls`
- Oracle JDBC URL、ユーザー、パスワード
- RWX 対応 StorageClass（再送キューと vendor MIB の共有用）
- UDP 162 を提供できる LoadBalancer と、許可済み送信元 CIDR
- External Secrets Operator、Vault 等で作る `snmp-trap-secrets`

必要キーは `oracle_jdbc_url`、`oracle_username`、`oracle_app_password`、`trap_api_token`、`viewer_username`、`web_viewer_password`、`snmpv3_auth_passphrase`、`snmpv3_priv_passphrase` である。平文 Secret YAML は Git に保存しない。

```bash
kubectl apply --server-side --dry-run=server -f deploy/kubernetes/production.yaml
kubectl apply -f deploy/kubernetes/production.yaml
kubectl -n snmp-trap-platform rollout status statefulset/trap-receiver
kubectl -n snmp-trap-platform rollout status deployment/monitoring-app
```

SNMPv3 は discovery と後続 Inform が同じ Engine ID に到達する必要がある。Service の `sessionAffinity: ClientIP` を削除してはならない。NAT 配下で送信元 IP が共有される場合は、NLB の source-IP preservation と接続分散要件を個別に検証する。

USM Secret を変更すると既存 PVC 内のローカライズ済み鍵と不一致になる。まず送信元と新旧キーの移行窓を設計し、受信 StatefulSet を停止して対象 USM PVC をバックアップ後に再作成し、1 Pod ずつ疎通確認する。無計画に2 Podを同時ローテーションしない。
