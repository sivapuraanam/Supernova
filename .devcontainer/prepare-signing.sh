#!/usr/bin/env bash
set -euo pipefail

required=(
  SUPERNOVA_KEYSTORE_BASE64
  SUPERNOVA_KEYSTORE_PASSWORD
  SUPERNOVA_KEY_ALIAS
  SUPERNOVA_KEY_PASSWORD
)

for name in "${required[@]}"; do
  if [[ -z "${!name:-}" ]]; then
    echo "Release signing secrets are not all configured; release builds will be unsigned."
    exit 0
  fi
done

umask 077
mkdir -p local
printf '%s' "$SUPERNOVA_KEYSTORE_BASE64" | base64 --decode > local/supernova-dev.jks

python3 - <<'PY'
import os
from pathlib import Path

def escape(value: str) -> str:
    return (value.replace("\\", "\\\\")
                 .replace("\n", "\\n")
                 .replace("\r", "\\r")
                 .replace(":", "\\:")
                 .replace("=", "\\=")
                 .replace("#", "\\#")
                 .replace("!", "\\!")
                 .replace(" ", "\\ "))

values = {
    "storeFile": "local/supernova-dev.jks",
    "storePassword": os.environ["SUPERNOVA_KEYSTORE_PASSWORD"],
    "keyAlias": os.environ["SUPERNOVA_KEY_ALIAS"],
    "keyPassword": os.environ["SUPERNOVA_KEY_PASSWORD"],
}
Path("local/keystore.properties").write_text(
    "".join(f"{key}={escape(value)}\n" for key, value in values.items()),
    encoding="utf-8",
)
PY

chmod 600 local/supernova-dev.jks local/keystore.properties
echo "Development release signing material is ready."
