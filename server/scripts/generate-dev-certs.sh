#!/usr/bin/env bash
set -euo pipefail

# Erzeugt ein selbstsigniertes TLS-Zertifikat für lokale/interne Tests in ./certs/.
# Für den Produktivbetrieb bitte Let's Encrypt (--profile letsencrypt) verwenden.

DOMAIN="${1:-localhost}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CERT_DIR="$(dirname "$SCRIPT_DIR")/certs"

mkdir -p "$CERT_DIR"

openssl req -x509 -nodes -newkey rsa:4096 \
  -keyout "$CERT_DIR/privkey.pem" \
  -out "$CERT_DIR/fullchain.pem" \
  -days 365 \
  -subj "/CN=${DOMAIN}" \
  -addext "subjectAltName=DNS:${DOMAIN},DNS:localhost,IP:127.0.0.1"

chmod 600 "$CERT_DIR/privkey.pem"
chmod 644 "$CERT_DIR/fullchain.pem"

echo "[Cyber Maps X] Dev-Zertifikate erstellt in: $CERT_DIR (Domain: $DOMAIN)"
