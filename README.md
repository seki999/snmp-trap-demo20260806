# SNMP Trap Production Platform

Java 21 / SNMP4J、Net-SNMP `snmptrapd`、Spring Boot、Oracle Database を使用した、本番配備を前提とする SNMP Trap 受信基盤です。SNMPv3 `authPriv` Trap/Inform、OID・Variable Binding（VB）変換、Trap名変換、API/画面認証、重複排除、永続再送キュー、複数受信・アプリノードを実装しています。

## 実装アーキテクチャ

```mermaid
flowchart LR
  D["監視対象 / Java Simulator"] -->|"SNMPv3 authPriv Inform UDP 162"| G["UDP Gateway\nconsistent hash"]
  G --> R1["snmptrapd receiver-a"]
  G --> R2["snmptrapd receiver-b"]
  R1 -->|"OID/VB/Trap名変換"| Q[("共有永続再送キュー")]
  R2 -->|"OID/VB/Trap名変換"| Q
  R1 -->|"Bearer Token / JSON"| H["HTTP Gateway"]
  R2 -->|"Bearer Token / JSON"| H
  H --> A1["Spring Boot A"]
  H --> A2["Spring Boot B"]
  A1 --> O[("Oracle FREEPDB1")]
  A2 --> O
  U["運用ブラウザー"] -->|"Basic Auth + HTTPS in production"| H
```

SNMPv3 discovery と後続 Inform は同じ authoritative Engine ID に到達する必要があるため、UDP Gateway は送信元 IP/port の consistent hash を使用します。Inform の応答後に API が停止した場合は JSON を共有 Volume へ原子的に保存し、復旧後にワーカーが再送します。`eventId` の Oracle 一意制約により再送は冪等です。

## 実行結果

以下の3枚は Docker 上で通知を受信し、Oracle に保存して一覧表示した結果です。

### 1. NORMAL Trap

![NORMAL Trap の保存・表示結果](docs/images/01-normal-trap.png)

### 2. TEMPERATURE_HIGH Trap

![TEMPERATURE_HIGH Trap の保存・表示結果](docs/images/02-temperature-high-trap.png)

### 3. DEVICE_ERROR Trap

![DEVICE_ERROR Trap の保存・表示結果](docs/images/03-device-error-trap.png)

## セキュリティ実装

| 境界 | 実装 |
|---|---|
| SNMP | v3、security level `authPriv`、SHA-256 authentication、AES-128 privacy |
| Trap API | `Authorization: Bearer`、固定時間比較、未認証は401 |
| Web画面 | Spring Security Basic Auth、BCrypt cost 12 |
| Secret | config tree / Docker Secrets。値を環境変数・Git・イメージへ格納しない |
| Container | 非root、read-only root filesystem、capability全削除、no-new-privileges |
| Database | Oracleポートをホスト非公開、Flyway migration、資格情報ファイル読込 |
| Web公開 | Kubernetes Ingress TLS。HTTPのCompose公開はローカル検証用 |

SNMP v2c と Community `public` は受け付けません。Simulator も `SNMP_VERSION=3` 以外を拒否します。

## Docker Compose 起動

前提は Docker Desktop / Docker Engine と Docker Compose v2、空きポート TCP 8080・UDP 162 です。Oracle はコンテナネットワーク内だけで公開されます。

PowerShell:

```powershell
.\scripts\generate-secrets.ps1
docker compose up -d --build
docker compose --profile tools run --rm iot-simulator temperature-high
```

Ubuntu Bash:

```bash
./scripts/generate-secrets.sh
docker compose up -d --build
docker compose --profile tools run --rm iot-simulator temperature-high
```

画面は <http://localhost:8080/> です。ユーザー名は `trap-viewer`、パスワードはローカル検証時のみ `runtime-secrets/web_viewer_password` から確認します。資格情報ファイルの内容をログやチケットへ貼り付けないでください。

## 通知の送信

```bash
docker compose --profile tools run --rm iot-simulator normal
docker compose --profile tools run --rm iot-simulator temperature-high
docker compose --profile tools run --rm iot-simulator device-error
```

Simulator の既定は Inform です。成功条件は UDP 書込みではなく、SNMP `RESPONSE`、`errorStatus=noError` です。`REPORT`（unknown user、wrong digest、decrypt error）を成功扱いしません。Trap方式へ切り替える場合は `SNMP_NOTIFICATION_TYPE=trap` を指定できますが、Trap自体に配送確認はないため、受信ログ・キュー・DBの eventId を追跡します。

## OID / VB / Trap名変換

SMIv2モジュール [SNMP-TRAP-PRODUCTION-MIB.txt](trap-receiver/mibs/SNMP-TRAP-PRODUCTION-MIB.txt) は `MODULE-IDENTITY`、`OBJECT-TYPE`、`NOTIFICATION-TYPE`、compliance/group定義を持ちます。依存する IETF `SNMPv2-SMI`、`SNMPv2-TC`、`SNMPv2-CONF` を版固定し、[manifest.sha256](trap-receiver/mibs/manifest.sha256) で検証します。

| 辞書 | 役割 |
|---|---|
| [trap-definitions.tsv](trap-receiver/dictionary/trap-definitions.tsv) | 通知OID → Trap名、eventType、severity |
| [varbind-definitions.tsv](trap-receiver/dictionary/varbind-definitions.tsv) | VB OID → JSON項目、必須、型、最大長 |

| Event | Notification OID | Trap名 |
|---|---|---|
| NORMAL | `1.3.6.1.4.1.99999.0.1` | `normalTrap` |
| TEMPERATURE_HIGH | `1.3.6.1.4.1.99999.0.2` | `temperatureHighTrap` |
| DEVICE_ERROR | `1.3.6.1.4.1.99999.0.3` | `deviceErrorTrap` |

イメージビルド時に次を失敗条件として検査します。

- MIB SHA-256 不一致
- SMIv2依存解決失敗
- Trap/VB OID、symbol、JSON field の重複
- 辞書とMIBのOID不一致
- required/type/maxLengthの不正

vendor MIB は `trap-receiver/mibs/vendor/` または本番KubernetesのRWX Volumeへ配置します。取得元、ライセンス、版、依存、ハッシュを台帳化し、複数vendor依存を解決後に配布します。処理規則を増やす場合はMIBだけでなく辞書・DTO検証・migration・testを同一リリースで更新します。

## 永続再送と重複排除

`forward-trap.sh` はAPIの非2xx・接続失敗時に `<eventId>.json` を一時ファイルから共有キューへ `mv` します。2つの `retry-queue.sh` は同じファイルを原子的にclaimし、成功時だけ削除します。APIは重複eventIdを200で受理し、Oracleにもunique constraintがあります。

```bash
docker compose exec trap-receiver-a sh -c "find /var/spool/snmp-trap-demo/queue -name '*.json' | wc -l"
docker compose logs -f trap-receiver-a trap-receiver-b monitoring-app-a monitoring-app-b
```

## Database migration

Hibernateによる自動DDL更新は使用しません。Flywayが V1 で基礎テーブルを作成し、V2で `eventId` と `receiverNode` を追加します。旧版データが存在する場合も削除せず、決定的なlegacy eventIdを回填してから非空・一意制約を設定します。アプリ起動時は `ddl-auto=validate` でschema driftを検出します。

既存OracleデータVolumeのアプリ資格情報をSecretへ移行する場合:

```bash
docker cp scripts/rotate-oracle-app-password.sh <oracle-container>:/tmp/rotate-oracle-app-password.sh
docker exec --user oracle <oracle-container> sh /tmp/rotate-oracle-app-password.sh
```

## Kubernetes 本番配置

[production.yaml](deploy/kubernetes/production.yaml) は次を含みます。

- monitoring-app Deployment 2 replicas + HPA
- trap-receiver StatefulSet 2 replicas + Pod固有USM PVC
- RWX再送キュー / vendor MIB PVC
- UDP LoadBalancer + ClientIP affinity
- HTTPS Ingress、readiness/liveness、resource limit、NetworkPolicy

適用前にイメージregistry、DNS、TLS Secret、外部Oracle、StorageClass、送信元CIDR、LoadBalancer annotationを環境値へ置換します。詳細は [Kubernetes 本番配置手順](deploy/kubernetes/README.md) を参照してください。これは環境固有値を含まない配備テンプレートであり、この作業では実クラスタへの適用は行っていません。

## 検証コマンド

```bash
docker compose config --quiet
docker compose build
docker compose up -d
docker compose ps
docker compose --profile tools run --rm iot-simulator normal
```

Java test は Maven 導入済み環境、または Mavenコンテナで実行します。

```bash
docker run --rm -v "$PWD/monitoring-app:/workspace" -w /workspace \
  maven:3.9.11-eclipse-temurin-21-alpine mvn test
```

## 停止

```bash
docker compose down
```

`docker compose down -v` はOracleデータ、USM状態、未送信キューを削除します。本番データや障害調査中のキューに対して実行しないでください。

## 文書

- [基本設計書](docs/基本設計書.md)
- [詳細設計書](docs/詳細設計書.md)
- [Net-SNMP辞書・変換設計書](docs/Net-SNMP辞書・変換設計書.md)
- [本番運用設計書](docs/本番運用設計書.md)
- [環境構築手順書](docs/環境構築手順書.md)
- [操作手順書](docs/操作手順書.md)
- [テスト仕様書](docs/テスト仕様書.md)

## 本番適用時に必ず決定する環境固有事項

実装済み機能とは別に、配備先ごとに次を決定・承認します。

- Enterprise OID `99999` を実割当OIDへ置換すること
- vendor MIBの再配布権、脆弱性検査、SBOM、イメージ署名
- UDP 162送信元CIDR、FW/NLB、NAT配下のsession affinity検証
- TLS証明書、Secret Manager、Oracle HA/backup/PITR、保存期間
- キュー深度・遅延・Inform成功率・認証失敗のSLOと監視通知先
- USM/API/Web/Oracle資格情報の無停止ローテーション手順と監査記録
