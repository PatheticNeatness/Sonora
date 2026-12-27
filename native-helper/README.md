# Sonora native FairPlay helper

`app/src/main/jniLibs/{arm64-v8a,x86_64}/libsonorahelper.so` is a statically linked
Go executable built from the AGPL-3.0 project [SyngUp/amcore-hiro-go](https://github.com/SyngUp/amcore-hiro-go).
The corresponding source tree is bundled in `native-helper/amcore-hiro-go/` (see its
`LICENSE`).

## Sonora-specific additions

- `cmd/sonora-helper/resolver.go`
  - On Android there is no `/etc/resolv.conf`, so the helper accepts DNS server
    addresses from `SONORA_DNS` (comma separated, supplied by the Sonora app from
    `ConnectivityManager.getLinkProperties()`), probes them, and falls back to
    public DNS if none respond.
- `cmd/sonora-helper/main.go`
  - Reads `SONORA_APPLE_USERNAME` / `SONORA_APPLE_PASSWORD` from the environment so
    the password never appears in the process command line.
  - Prints the 2FA prompt with a trailing newline so the app can detect it while
    reading stderr line by line and write the code to stdin.
- `cmd/sonora-helper/sdk.go`
  - Emits `PROGRESS <0-100>` lines on stderr while downloading so Sonora can show
    download progress.
- `cmd/sonora-helper/` is a copy of upstream `cmd/amcore/` plus the additions above.

No other upstream files were modified.

## Rebuilding

Requires Go 1.27+ with `CGO_ENABLED=0`:

```powershell
cd native-helper/amcore-hiro-go
$env:CGO_ENABLED='0'
$env:GOOS='linux'
$env:GOARCH='arm64'
go build -trimpath -ldflags '-s -w' -o ../../app/src/main/jniLibs/arm64-v8a/libsonorahelper.so ./cmd/sonora-helper
$env:GOARCH='amd64'
go build -trimpath -ldflags '-s -w' -o ../../app/src/main/jniLibs/x86_64/libsonorahelper.so ./cmd/sonora-helper
```

The files are intentionally named `libsonorahelper.so` so Android's package manager
extracts them to the app's read-only native library directory (`extractNativeLibs`
via `packaging.jniLibs.useLegacyPackaging = true`). That is the only app-private
location executable under Android 10+ W^X without root. The helper runs as the
ordinary app UID.

`app/src/main/assets/native/cacerts.pem` is the Android CA bundle plus Apple Root
CA, Apple Root CA - G2 and Apple Root CA - G3, used only by the helper
(`SSL_CERT_FILE`). Sonora copies it to app-private storage on first run.
