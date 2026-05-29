#!/usr/bin/env bash
# Configure anki.chelonix.org as a custom domain for the Cloud Run service.
#
# Run ONCE after the first deploy:
#   bash deploy/setup-domain.sh

set -euo pipefail

if [[ -f .env ]]; then
  set -a; source .env; set +a
fi

PROJECT="${GOOGLE_CLOUD_PROJECT:?Set GOOGLE_CLOUD_PROJECT}"
REGION="${GOOGLE_CLOUD_REGION:-europe-west1}"
SERVICE="anki-card-agent"
DOMAIN="anki.chelonix.org"

log() { echo "▶ $*"; }

# ── 1. Map the domain to Cloud Run (non-blocking) ─────────────────────────────
log "Mapping ${DOMAIN} to Cloud Run service ${SERVICE}..."
gcloud beta run domain-mappings create \
  --service "$SERVICE" \
  --domain "$DOMAIN" \
  --region "$REGION" \
  --project "$PROJECT" \
  --quiet 2>&1 || log "Mapping may already exist — continuing."

# ── 2. Print DNS record ───────────────────────────────────────────────────────
# The CNAME target for Cloud Run is always ghs.googlehosted.com.
echo ""
echo "════════════════════════════════════════════════════════"
echo "  📋  Add this DNS record at Gandi for chelonix.org:"
echo "════════════════════════════════════════════════════════"
echo ""
echo "  Type  : CNAME"
echo "  Name  : anki"
echo "  Value : ghs.googlehosted.com."
echo ""
echo "  Gandi: https://admin.gandi.net/domain/chelonix.org/records"
echo ""
echo "  ⚠️  Then add this redirect URI in Google OAuth:"
echo "      https://${DOMAIN}/"
echo "      https://console.cloud.google.com/apis/credentials"
echo ""
echo "  Once DNS propagates, check status with:"
echo "      bash deploy/check-domain.sh"
echo "════════════════════════════════════════════════════════"
