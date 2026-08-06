# Net-SNMP辞書・変換設計書

## 1. 適用範囲

Trap受信serverに導入するNet-SNMP `snmptrapd`のSNMPv3受信、USM、MIB配置、notification OID/Trap名/VB変換、API転送、永続再送を定義する。

## 2. 受信ポリシー

`authUser log,execute trap-ingest priv` により、securityName `trap-ingest` かつsecurity level `authPriv`だけへlogとhandler実行を許可する。v1/v2c community authorizationは定義しない。receiverはcontainer内部UDP 1162、gateway/serviceは外部UDP 162をlistenする。

Informではreceiverがauthoritative engineであり、送信元はdiscovery ReportからEngine IDを取得後にauthPriv Informを送る。Trapではsender engine IDにlocalizedしたuserが必要である。この差をentrypointが別々の`createUser`として作成する。

## 3. MIB directory

| 区分 | Source | Container | 管理 |
|---|---|---|---|
| IETF標準 | `mibs/ietf/*.txt` | `/opt/snmp/mibs/ietf` | upstream version固定 + hash |
| Project | `SNMP-TRAP-PRODUCTION-MIB.txt` | `/opt/snmp/mibs` | Git review + REVISION + hash |
| Vendor | `mibs/vendor/` / RWX PVC | `/opt/snmp/mibs/vendor` | license台帳 + version + hash |

`MIBDIRS`は上記3directory、`MIBS`はproject moduleを指定する。複数vendor moduleのIMPORTSは同じsearch pathで解決する。名称衝突時はmodule-qualified symbolを使用し、OID重複をrelease前に拒否する。

## 4. Dictionary schema

### 4.1 trap-definitions.tsv

`notificationOid|trapName|eventType|severity`。notificationOidとtrapNameは一意で、project/vendor MIBの`NOTIFICATION-TYPE`と同じnumeric OIDでなければならない。

### 4.2 varbind-definitions.tsv

`oid|symbol|jsonField|required|valueType|maxLength`。OID/symbol/jsonFieldは一意。valueTypeは`string`、`number`、`datetime`、`uuid`。requiredは`true|false`、maxLengthは正の整数とする。

辞書はnumeric OIDをruntime lookup keyとするため、MIB loading localeやdisplay formatが変わっても変換動作を維持する。symbolはreviewとbuild-time cross validationに使用する。

## 5. Build-time validation

`validate-mib-bundle.sh` は次の順に検査する。

1. `sha256sum -c manifest.sha256`
2. IETF/project/vendor search pathで`snmptranslate`を実行
3. dictionary列数、文字種、duplicate、required/type/maxLengthを検査
4. 全trapName/symbolのMIB→numeric OIDを解決
5. MIB OIDとdictionary OIDが完全一致することを検査

1件でも不一致ならDocker image buildを失敗させる。hash更新だけでvalidationを迂回してはならない。

## 6. Runtime conversion

`snmptrapd -On`のhandler stdinはhost、transport address、VB行で構成される。scriptはsnmpTrapOID.0をnotification keyとしてtrap dictionaryを引き、各enterprise VBをvarbind dictionaryへmapする。valueは最大長と型を検証後、`jq`でescapeしてJSONへ変換する。

Trap定義のeventType/severityとVB値が異なる場合はspoofingまたはdictionary driftとしてrejectする。unknown OIDはoptionalなら無視できるが、unknown notification、required missing、invalid UUID/datetime/numberはevent全体をrejectする。

## 7. Delivery

API requestにはSecret fileから取得したBearer tokenを付与し、connect timeout 3秒、total timeout 10秒とする。成功はHTTP 2xxである。failure時はpayloadを`.<eventId>.<pid>`へ書き、fsync対象の永続Volume上で`<eventId>.json`へrenameする設計とする。現実装はatomic renameを使用し、filesystem/StorageClassのdurabilityは配備先で確認する。

workerはclaim renameにより複数receiver間の二重送信を抑止する。response 200（duplicate含む）もdelivery完了としてqueueから削除する。

## 8. Dynamic vendor MIB

vendor PVC更新はstagingで依存解決、hash/license台帳、dictionary testを完了してから本番へ反映する。既存numeric OID処理はMIB file更新なしでも動作するが、新規OIDのruntime受入れにはdictionary/image releaseが必要である。MIBだけのhot swapで新規eventを自動許可しないことが安全境界である。

## 9. Error classification

| Error | Action | Alert |
|---|---|---|
| unknownEngineID discovery | Report応答、後続Inform待機 | 通常は対象外 |
| unknownUser/wrongDigest/decrypt | reject | 即時security alert |
| unknown notification / invalid VB | reject + structured log | dictionary/device調査 |
| API non-2xx/timeout | persistent enqueue | queue age threshold |
| queue write failure | error + container unhealthy化対象 | immediate critical |
| duplicate eventId | 200 + no duplicate insert | metric only |

## 10. Change procedure

1. MIB取得元、license、revision、hash、dependencyを記録する。
2. MIBとtrap/VB dictionaryを同一branchで更新する。
3. DTO/DB column制約が変わる場合はcode/migration/testも更新する。
4. image buildでbundle validationを実行する。
5. SNMPv3 TrapとInform、3event、invalid credential、unknown OIDをtestする。
6. staged rolloutし、認証失敗率、queue、duplicate、DB保存を監視する。
7. rollbackはMIB個別差戻しでなく検証済みimage版単位で行う。
