#!/usr/bin/env bash
# Signs a release APK: signing/sign.sh <keystore> <apk to sign> <signed apk>
# The password of the keystore is read from KEYSTORE_PASSWORD.
#
# lineage.bin is public. It holds the proof, signed by the key of versions up to 1.2.0, that the
# current key replaces it: with it Android 9 and later accept the APK as an update of those versions.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
apksigner="${ANDROID_HOME:?}/build-tools/37.0.0/apksigner"
certificate=88f1dd29bce8c12ae3927304ad018f776492acd2ede66f1c18623d0c02a30d7b

"$apksigner" sign --ks "$1" --ks-key-alias release --ks-pass env:KEYSTORE_PASSWORD \
  --lineage "$here/lineage.bin" --rotation-min-sdk-version 28 \
  --v1-signing-enabled false --v2-signing-enabled false --v3-signing-enabled true --v4-signing-enabled false \
  --out "$3" "$2"
# Nothing must be published with another key, or without the proof.
"$apksigner" verify --print-certs "$3" | grep "certificate SHA-256 digest: $certificate"
"$apksigner" lineage --in "$3" --print-certs | grep -c "certificate SHA-256 digest" | grep -qx 2
