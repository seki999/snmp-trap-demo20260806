# Net-SNMP 辞書・変換設計書

## 1. 目的と適用範囲

本書は Trap 受信サーバーに導入する `snmptrapd` / Net-SNMP の実装仕様を定義する。対象機能は SNMP v2c Trap 受信、通知 OID から Trap 名への変換、Variable Binding（VB）から JSON への変換、辞書管理、MIB 配置、検証および障害時動作である。Oracle 保存と画面表示は Spring Boot の責務とし、本書では受信情報が API へ渡る境界までを扱う。

## 2. 処理構成

```mermaid
sequenceDiagram
  participant I as IoT Simulator
  participant S as snmptrapd
  participant F as forward-trap.sh
  participant D as Trap/VB辞書
  participant A as Spring Boot API
  participant O as Oracle
  I->>S: SNMP v2c Trap / UDP 162
  S->>F: 受信元 + 数値OID/VB（標準入力）
  F->>D: 通知OID・VB OIDを検索
  D-->>F: Trap名・eventType・severity・JSON項目・型制約
  F->>F: 必須、型、長さ、相互整合性を検証
  F->>A: POST /api/traps（JSON）
  A->>O: SNMP_TRAP_EVENTへ保存
```

`snmptrapd` は `-On` で数値 OID を出力する。受信処理は MIB の表示名に依存せず、辞書の数値 OID を検索キーとする。MIB は人間向けのシンボル名解決と、ビルド時の辞書相互検証に使用する。

## 3. 管理ファイルと配置

| 種別 | Git 管理元 | コンテナ配置先 | 役割 |
|---|---|---|---|
| MIB | `trap-receiver/mibs/SNMP-TRAP-DEMO-MIB.txt` | `/usr/share/snmp/mibs/SNMP-TRAP-DEMO-MIB.txt` | OID 階層とシンボル名 |
| Trap 定義 | `trap-receiver/dictionary/trap-definitions.tsv` | `/etc/snmp-trap-demo/dictionary/trap-definitions.tsv` | 通知 OID、Trap 名、業務列挙値 |
| VB 定義 | `trap-receiver/dictionary/varbind-definitions.tsv` | `/etc/snmp-trap-demo/dictionary/varbind-definitions.tsv` | VB OID、JSON項目、入力制約 |
| 変換処理 | `trap-receiver/scripts/forward-trap.sh` | `/usr/local/bin/forward-trap.sh` | 受信、変換、検証、API転送 |
| 辞書検証 | `trap-receiver/scripts/validate-dictionary.sh` | `/usr/local/bin/validate-dictionary.sh` | 形式、重複、MIB整合性検証 |

外部ボリュームによる実行中の差し替えは行わない。MIB、辞書、スクリプトを同じコンテナイメージへ格納し、Git の変更単位と配布単位を一致させる。辞書パスは `TRAP_DICTIONARY` と `VARBIND_DICTIONARY` でテスト時のみ切り替えられる。

## 4. Trap 定義辞書

区切り文字は `|`、文字コードは UTF-8、先頭が `#` の行と空行はコメントとして無視する。列順は固定である。

```text
notificationOid|trapName|eventType|severity
1.3.6.1.4.1.99999.0.2|temperatureHighTrap|TEMPERATURE_HIGH|WARNING
```

| 列 | 意味 | 検証規則 |
|---|---|---|
| `notificationOid` | `snmpTrapOID.0` の値 | 数字とドット、一意、MIB の Trap 名と同じ OID |
| `trapName` | 保存・表示するシンボル名 | lowerCamelCase、一意、MIB に存在 |
| `eventType` | VB に期待する業務イベント種別 | 大文字とアンダースコア、一意 |
| `severity` | VB に期待する重大度 | `INFO` / `WARNING` / `CRITICAL` |

通知 OID を唯一の検索キーとする。`eventType` や `severity` から Trap 名を逆算しない。これにより、送信側が名称 VB を改ざんしても別の通知として誤分類しない。

## 5. VB 定義辞書

```text
oid|symbol|jsonField|required|valueType|maxLength
1.3.6.1.4.1.99999.1.5|temperature|temperature|true|number|32
```

| 列 | 意味 | 検証規則 |
|---|---|---|
| `oid` | 受信 VB の数値 OID | 数字とドット、一意、MIB シンボルと同じ OID |
| `symbol` | MIB のオブジェクト名 | 英数字 lowerCamelCase、一意、MIB に存在 |
| `jsonField` | API へ渡す JSON 項目 | 英数字 lowerCamelCase、一意、変換処理が対応済み |
| `required` | 必須フラグ | `true` / `false`。現行7項目はすべて `true` |
| `valueType` | 値の検証種別 | `string` / `number` / `datetime` |
| `maxLength` | 引用符除去後の最大文字数 | 1以上の整数 |

未知の VB OID は、SNMP の拡張性を妨げないため無視する。既知の必須 VB が最終的に空の場合は Trap 全体を拒否する。`number` は符号付き整数または小数、`datetime` は ISO-8601 のローカル日時先頭形式を検査し、Spring Boot が最終的に `Double` と `LocalDateTime` へ変換する。

## 6. 受信入力と変換アルゴリズム

`traphandle default` は次の形式を標準入力へ渡す。

```text
UDP: [172.20.0.5]:12345->[172.20.0.4]:162
172.20.0.5
.1.3.6.1.6.3.1.1.4.1.0 .1.3.6.1.4.1.99999.0.2
.1.3.6.1.4.1.99999.1.1 "iot-001"
```

処理順序は次のとおり。

1. 先頭2行を受信元としてログへ記録する。
2. 以降を最初の空白で OID と値に分割し、OID の先頭ドットと値の外側引用符を除去する。
3. `snmpTrapOID.0` を通知 OID として保持する。
4. 各 VB OID を VB 定義辞書で検索し、最大長と型を検証して内部項目へ格納する。
5. 通知 OID を Trap 定義辞書で検索し、Trap 名、期待 `eventType`、期待 `severity` を取得する。
6. 7つの必須 VB が存在し、辞書の期待値と VB 値が一致することを確認する。
7. `trapOid` と `trapName` を含む JSON を生成し、API が 2xx を返すことを `curl --fail` で確認する。

## 7. API 出力仕様

```json
{
  "trapOid": "1.3.6.1.4.1.99999.0.2",
  "trapName": "temperatureHighTrap",
  "deviceId": "iot-001",
  "deviceName": "Temperature Sensor",
  "eventType": "TEMPERATURE_HIGH",
  "severity": "WARNING",
  "temperature": 85.5,
  "message": "Temperature exceeded threshold",
  "eventTime": "2026-08-06T13:00:00"
}
```

`trapOid` は受信事実の追跡、`trapName` は運用者の判読性のため両方を Oracle へ保存する。変換後名称だけを保存して元 OID を失わない設計とする。

## 8. エラー処理

| 条件 | ログ接頭辞 | 動作 |
|---|---|---|
| 辞書ファイルなし | `Trap名変換失敗` / `VB変換失敗` | HTTP 転送せず終了1 |
| 未登録通知 OID | `Trap名変換失敗` | `unknownTrap` へ代替せず終了1 |
| 値の型・長さ不正 | `VB変換失敗` | HTTP 転送せず終了1 |
| 必須 VB 不足 | `Trap の解析失敗` | HTTP 転送せず終了1 |
| eventType / severity 不一致 | `Trap の整合性エラー` | 改ざんまたは版不整合として終了1 |
| API 非2xx・通信不可 | `Spring Boot への転送失敗` | 終了1。現行構成は自動再送しない |

UDP Trap 自体には配送確認がない。現行の `traphandle` は Trap ごとにプロセスを起動し、小規模な辞書を毎回読み込む。大量受信、再送、重複排除、永続キュー、レート制限、複数受信ノードは本構成の対象外である。

## 9. ビルド時検証

`Dockerfile` は `validate-dictionary.sh` を実行し、次のいずれかがあればイメージ作成を失敗させる。

- 列数、OID形式、列挙値、最大長の形式不正
- OID、Trap名、eventType、MIBシンボル、JSON項目の重複
- 辞書のシンボルが MIB に存在しない
- `snmptranslate -On` の結果と辞書 OID が一致しない

```bash
docker compose build snmptrapd
docker compose run --rm --no-deps --entrypoint validate-dictionary.sh snmptrapd
```

## 10. 変更・リリース・ロールバック

1. OID 台帳を確認し、既存 OID を再利用せず新番号を採番する。
2. MIB と該当辞書を同じ変更で更新する。
3. 新しい `jsonField` の場合だけ `forward-trap.sh`、DTO、Entity、画面を更新する。
4. Simulator、単体テスト、異常系テスト、Compose E2E、Oracle 検索を更新する。
5. イメージを再ビルドし、辞書検証成功後に配布する。
6. 障害時は MIB・辞書・コードを個別に戻さず、直前の検証済みイメージへ戻す。

## 11. セキュリティと本番化境界

現行はローカル学習・検証用の SNMP v2c Community `public` であり、暗号化、送信元認証、秘密情報保護を提供しない。MIB は Debian 最小イメージで動作させる自己完結型 `OBJECT IDENTIFIER` 辞書であり、完全な SMIv2 型定義ではない。

本番では SNMPv3 `authPriv`、送信元ネットワーク制限、Community 廃止、正式なベンダー MIB と標準 MIB のライセンス台帳、MIB 改訂番号、署名済み成果物、変更承認、受信キュー、再送／重複排除、メトリクスとアラートを別途設計する。これらは現行実装済み機能として扱わない。
