#!/usr/bin/env bash
# Creates the one key every Feedbrake release is signed with. Run once, on your own computer.
# Lose this file or its password and existing users can never update, so keep a backup.
set -euo pipefail
out="feedbrake-release.jks"
[ -e "$out" ] && { echo "$out already exists. Not overwriting it."; exit 1; }
read -rsp "Choose a password (at least 6 characters): " FEEDBRAKE_PW; echo
export FEEDBRAKE_PW
keytool -genkeypair -keystore "$out" -storetype PKCS12 -alias feedbrake \
  -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Feedbrake" \
  -storepass:env FEEDBRAKE_PW
base64 < "$out" | tr -d '\n' > "$out.base64"
echo
echo "Now add two repository secrets on GitHub (Settings > Secrets and variables > Actions):"
echo "  FEEDBRAKE_KEYSTORE_BASE64    the contents of $out.base64"
echo "  FEEDBRAKE_KEYSTORE_PASSWORD  the password you just chose"
echo "Then back up $out somewhere safe and delete $out.base64."
