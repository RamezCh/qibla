#!/usr/bin/env bash
# Signs a bundle with the upload key from UPLOAD_KEY (base64) and UPLOAD_KEY_PASSWORD.
set -euo pipefail
umask 077
[[ -n "${UPLOAD_KEY:-}" && -n "${UPLOAD_KEY_PASSWORD:-}" ]] || { echo "The upload key is not stored yet. See release/README.md." >&2; exit 1; }
key=$(mktemp)
trap 'rm -f "$key"' EXIT
base64 -di <<<"$UPLOAD_KEY" >"$key"
UPLOAD_KEY_PASSWORD=$(tr -d '\r\n' <<<"$UPLOAD_KEY_PASSWORD")
export UPLOAD_KEY_PASSWORD
jarsigner -keystore "$key" -storepass:env UPLOAD_KEY_PASSWORD -keypass:env UPLOAD_KEY_PASSWORD \
  -sigalg SHA256withRSA -digestalg SHA-256 "$1" upload >/dev/null || { echo "Signing failed." >&2; exit 1; }
jarsigner -verify "$1" | grep -q '^jar verified' || { echo "The signature could not be verified." >&2; exit 1; }
echo "Signed."
