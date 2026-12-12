#!/usr/bin/env bash
# Verifies an Android release APK before it is published:
#  1. zip alignment (4-byte, and 16 KB pages for native libraries on Android 15+ devices);
#  2. signature valid with APK Signature Scheme v2 AND v3 (v1 kept for old devices);
#  3. signed by the official GCPShot certificate pinned in android/signing-cert.sha256;
#  4. not debuggable, not signed with an Android debug key, versionName matches package.json.
# Usage: scripts/verify-android-apk.sh path/to/app.apk [expected-version]
set -euo pipefail

apk="${1:?Uso: verify-android-apk.sh <apk> [versao]}"
expected_version="${2:-}"
root="$(cd "$(dirname "$0")/.." && pwd)"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
test -n "$sdk" || { echo "ANDROID_HOME não definido" >&2; exit 2; }
bt="$(ls -d "$sdk"/build-tools/* | sort -V | tail -1)"
apksigner="$bt/apksigner"
zipalign="$bt/zipalign"
aapt2="$bt/aapt2"

echo "== APK: $apk ($(du -h "$apk" | cut -f1))"
echo "== build-tools: $(basename "$bt")"

echo "== 1. Alinhamento"
"$zipalign" -c 4 "$apk" >/dev/null && echo "zipalign 4 bytes: OK"
if "$zipalign" -c -P 16 4 "$apk" >/dev/null 2>&1; then
  echo "Páginas de 16 KB (Android 15+): OK"
else
  echo "::warning::Bibliotecas nativas não alinhadas a 16 KB"
fi

echo "== 2. Assinatura"
out="$("$apksigner" verify --verbose --print-certs --min-sdk-version 26 "$apk")"
echo "$out" | grep -E "Verified using|Number of signers|certificate (DN|SHA-256 digest)"
echo "$out" | grep -q "Verified using v2 scheme (APK Signature Scheme v2): true" || { echo "::error::Assinatura v2 ausente"; exit 1; }
echo "$out" | grep -q "Verified using v3 scheme (APK Signature Scheme v3): true" || { echo "::error::Assinatura v3 ausente"; exit 1; }
if echo "$out" | grep -qE "certificate DN: .*CN=Android Debug"; then
  echo "::error::APK assinado com chave de DEBUG — não pode ser publicado"; exit 1
fi

echo "== 3. Certificado oficial"
# The line prefix changes between build-tools versions ("Signer #1 certificate ..." in 35,
# "Signer (minSdkVersion=..) certificate ..." in newer ones): match only the digest itself.
digests="$(echo "$out" | grep -oiE 'certificate SHA-256 digest: [0-9a-f]{64}' | awk '{print $NF}' | sort -u)"
if [ "$(echo "$digests" | grep -c .)" -ne 1 ]; then
  echo "::error::Não foi possível identificar um único certificado de assinatura"; echo "$out"; exit 1
fi
actual="$(echo "$digests" | tr 'a-f' 'A-F' | sed 's/../&:/g; s/:$//')"
pinned="$(tr -d ' \r\n' < "$root/android/signing-cert.sha256" | tr 'a-f' 'A-F')"
echo "Esperado: $pinned"
echo "Obtido:   $actual"
if [ "$actual" != "$pinned" ]; then
  echo "::error::Certificado diferente do oficial: usuários não conseguiriam atualizar por cima"; exit 1
fi
echo "Certificado oficial: OK"

echo "== 4. Manifesto"
badging="$("$aapt2" dump badging "$apk")"
echo "$badging" | head -1
echo "$badging" | grep -q "application-debuggable" && { echo "::error::APK depurável (debuggable)"; exit 1; }
if [ -n "$expected_version" ]; then
  echo "$badging" | head -1 | grep -q "versionName='$expected_version'" || { echo "::error::versionName diferente de $expected_version"; exit 1; }
fi
echo "== APK verificado com sucesso"
