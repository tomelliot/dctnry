#!/usr/bin/env bash
# Generates the local release-signing keystore (git-ignored). Run once per machine.
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ -f keystore.properties ]]; then echo "keystore.properties already exists"; exit 0; fi
pass="$(head -c 24 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 24)"
keytool -genkeypair -keystore wortlaut.keystore -storetype PKCS12 -alias wortlaut \
  -keyalg RSA -keysize 4096 -validity 36500 -storepass "$pass" -keypass "$pass" \
  -dname "CN=Wortlaut local build" >/dev/null 2>&1
umask 077
printf 'storeFile=wortlaut.keystore\nstorePassword=%s\nkeyAlias=wortlaut\nkeyPassword=%s\n' "$pass" "$pass" > keystore.properties
echo "created wortlaut.keystore and keystore.properties (both git-ignored)"
