# SNMP Trap Demo

Java 21 の IoT Simulator が SNMP v2c Trap を送信し、`snmptrapd` が JSON に変換して Spring Boot へ転送します。Spring Boot は Oracle Database Free に保存し、Thymeleaf の一覧画面に表示します。

## アーキテクチャ

```mermaid
flowchart LR
  S[Java IoT Simulator] -->|SNMP v2c Trap<br/>UDP 162| T[snmptrapd]
  T -->|HTTP POST / JSON<br/>8080| A[Spring Boot]
  A -->|JDBC<br/>1521| O[(Oracle FREEPDB1)]
  U[Browser] -->|HTTP GET /traps| A
```

## 実行結果

以下は Docker Compose 上で実際に Trap を送信し、Oracle に保存した後の画面です。

### 1. NORMAL Trap

![NORMAL Trap の保存・表示結果](docs/images/01-normal-trap.png)

### 2. TEMPERATURE_HIGH Trap

![TEMPERATURE_HIGH Trap の保存・表示結果](docs/images/02-temperature-high-trap.png)

### 3. DEVICE_ERROR Trap

![DEVICE_ERROR Trap の保存・表示結果](docs/images/03-device-error-trap.png)

## 前提条件

- Docker Desktop または Docker Engine
- Docker Compose v2
- ホストの UDP 162、TCP 8080、TCP 1521 が未使用であること
- 初回ビルド時にコンテナイメージと Maven 依存関係を取得できること

## 最短の起動手順

プロジェクトルートで実行します。Oracle の初回起動には数分かかる場合があります。

```bash
docker compose up -d --build
docker compose run --rm iot-simulator temperature-high
```

ブラウザーで <http://localhost:8080/traps> を開き、`TEMPERATURE_HIGH` の行を確認します。

## Trap の送信例

```bash
docker compose run --rm iot-simulator normal
docker compose run --rm iot-simulator temperature-high
docker compose run --rm iot-simulator device-error
```

送信先は `SNMP_HOST`、`SNMP_PORT`、`SNMP_COMMUNITY` で変更できます。Compose の初期値は `snmptrapd`、`162`、`public` です。

## MIB・変換辞書と Trap 名変換

[SNMP-TRAP-DEMO-MIB.txt](trap-receiver/mibs/SNMP-TRAP-DEMO-MIB.txt) をコンテナ内の `/usr/share/snmp/mibs` に配置し、通知 OID と Trap 名を管理します。

実行時の変換規則は次の2ファイルに分離しています。

- [trap-definitions.tsv](trap-receiver/dictionary/trap-definitions.tsv): 通知 OID → Trap 名、`eventType`、`severity`
- [varbind-definitions.tsv](trap-receiver/dictionary/varbind-definitions.tsv): VB OID → MIB シンボル、JSON 項目、必須・型・最大長

イメージ作成時に [validate-dictionary.sh](trap-receiver/scripts/validate-dictionary.sh) が形式、重複および全項目の MIB/OID 整合性を検証します。変換後の `trapOid` と `trapName` は JSON、Oracle、一覧画面まで保持されます。

| イベント | 通知 OID | Trap 名 |
|---|---|---|
| NORMAL | `1.3.6.1.4.1.99999.0.1` | `normalTrap` |
| TEMPERATURE_HIGH | `1.3.6.1.4.1.99999.0.2` | `temperatureHighTrap` |
| DEVICE_ERROR | `1.3.6.1.4.1.99999.0.3` | `deviceErrorTrap` |

辞書の名前解決は次のコマンドで確認できます。

```bash
docker compose run --rm --no-deps --entrypoint snmptranslate snmptrapd \
  -M /usr/share/snmp/mibs -m SNMP-TRAP-DEMO-MIB \
  -On SNMP-TRAP-DEMO-MIB::deviceErrorTrap
```

辞書管理方式、MIB 配置、VB 変換、未知 OID および不整合時の処理は [Net-SNMP 辞書・変換設計書](docs/Net-SNMP辞書・変換設計書.md) と [詳細設計書](docs/詳細設計書.md#8-辞書管理方式) に記載しています。

## ログ確認

```bash
docker compose logs oracle-db
docker compose logs monitoring-app
docker compose logs snmptrapd
docker compose logs -f monitoring-app snmptrapd
```

## 停止とデータ削除

```bash
docker compose down
```

Oracle の保存データも削除する場合だけ、次を実行します。

```bash
docker compose down -v
```

## ディレクトリ構成

```text
snmp-trap-demo/
├── docker-compose.yml
├── README.md
├── docs/                  日本語設計書・手順書
├── iot-simulator/         SNMP4J 送信コンソール
├── trap-receiver/         snmptrapd、MIB、Trap/VB辞書、検証・JSON転送スクリプト
└── monitoring-app/        REST API・JPA・Thymeleaf
```

詳細は [基本設計書](docs/基本設計書.md)、[詳細設計書](docs/詳細設計書.md)、[Net-SNMP 辞書・変換設計書](docs/Net-SNMP辞書・変換設計書.md)、[環境構築手順書](docs/環境構築手順書.md)、[操作手順書](docs/操作手順書.md)、[テスト仕様書](docs/テスト仕様書.md) を参照してください。

## 制約事項

- SNMP v2c のデモであり、Community `public` は暗号化も強い認証も提供しません。
- 資格情報はローカルデモ専用の固定値です。本番では Docker Secrets 等へ置き換えてください。
- プロジェクト固有の自己完結型 MIB と Trap/VB 変換辞書をイメージ内で版管理します。完全な SMIv2 標準 MIB 依存、外部 MIB 配布基盤、動的差し替え、複数ベンダー MIB の依存解決は対象外です。
- SNMPv3、Inform、認証・認可、再送キュー、複数ノード構成は対象外です。
- Trap は UDP のため、Simulator の「送信成功」は受信・保存の保証ではありません。各コンテナのログと画面で確認します。
