#!/usr/bin/env bash
# Check the status of the anki.chelonix.org domain mapping and SSL certificate.
#
# Usage:
#   bash deploy/check-domain.sh

set -euo pipefail

if [[ -f .env ]]; then
  set -a; source .env; set +a
fi

PROJECT="${GOOGLE_CLOUD_PROJECT:?Set GOOGLE_CLOUD_PROJECT}"
REGION="${GOOGLE_CLOUD_REGION:-europe-west1}"
DOMAIN="anki.chelonix.org"

echo "── Domain mapping status ─────────────────────────────────"
gcloud beta run domain-mappings describe \
  --domain "$DOMAIN" \
  --region "$REGION" \
  --project "$PROJECT" \
  --format="yaml(status)" &
DESCRIBE_PID=$!
sleep 10
if kill -0 $DESCRIBE_PID 2>/dev/null; then
  kill $DESCRIBE_PID
  echo "  (gcloud describe timed out — domain mapping still provisioning)"
fi

echo ""
echo "── Live check ────────────────────────────────────────────"
if curl -sf --max-time 5 "https://${DOMAIN}/" -o /dev/null; then
  echo "  ✅  https://${DOMAIN}/ is reachable"
else
  echo "  ⏳  https://${DOMAIN}/ not yet reachable (DNS propagation or SSL pending)"
fi
