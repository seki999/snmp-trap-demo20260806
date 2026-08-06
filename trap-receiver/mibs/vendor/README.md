# Vendor MIB 配置領域

承認済みベンダー MIB はベンダーごとのサブディレクトリへ配置し、入手元、ライセンス、版、SHA-256 を `../manifest.sha256` と変更台帳へ登録する。

配置後は次を実行し、依存 MIB を含む全モジュールの解決に成功してから受信ノードへ反映する。

```bash
docker compose run --rm --no-deps --entrypoint validate-mib-bundle.sh trap-receiver-a
docker compose kill -s HUP trap-receiver-a trap-receiver-b
```

既存 OID の意味を変更する MIB、入手元や利用許諾が不明な MIB、Manifest とハッシュが一致しない MIBは使用しない。
