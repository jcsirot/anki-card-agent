#!/usr/bin/env bash
# Set up or update Workload Identity Federation for GitHub Actions deployment.
#
# Restricts deployment credentials to this repository's main branch.
# Prerequisites:
#   - gcloud CLI authenticated with owner/editor on the project
#   - GOOGLE_CLOUD_PROJECT set
#   - GITHUB_REPO set to "owner/repo" (e.g. "jsirot/anki-card-agent")
#
# Usage:
#   GOOGLE_CLOUD_PROJECT=my-project GITHUB_REPO=owner/repo bash deploy/setup-wif.sh

set -euo pipefail

PROJECT="${GOOGLE_CLOUD_PROJECT:?Set GOOGLE_CLOUD_PROJECT}"
GITHUB_REPO="${GITHUB_REPO:?Set GITHUB_REPO (owner/repo)}"
REGION="${GOOGLE_CLOUD_REGION:-europe-west1}"
SERVICE="anki-card-agent"
SA_NAME="${SERVICE}-sa"
SA_EMAIL="${SA_NAME}@${PROJECT}.iam.gserviceaccount.com"
POOL_ID="${SERVICE}-github-pool"
PROVIDER_ID="${SERVICE}-github-provider"

log() { echo "▶ $*"; }

# ── 1. Ensure the runtime SA has deployment permissions ──────────────────────
log "Enabling IAM Credentials API (required for WIF token exchange)..."
gcloud services enable iamcredentials.googleapis.com --project "$PROJECT" --quiet

log "Granting Artifact Registry writer to ${SA_EMAIL}..."
gcloud projects add-iam-policy-binding "$PROJECT" \
  --member="serviceAccount:${SA_EMAIL}" \
  --role="roles/artifactregistry.writer" \
  --condition=None --quiet

log "Granting Cloud Run developer to ${SA_EMAIL}..."
gcloud projects add-iam-policy-binding "$PROJECT" \
  --member="serviceAccount:${SA_EMAIL}" \
  --role="roles/run.developer" \
  --condition=None --quiet

log "Granting iam.serviceAccountUser on ${SA_EMAIL} to itself..."
gcloud iam service-accounts add-iam-policy-binding "${SA_EMAIL}" \
  --member="serviceAccount:${SA_EMAIL}" \
  --role="roles/iam.serviceAccountUser" \
  --project "$PROJECT" --quiet

# ── 2. Create Workload Identity Pool ─────────────────────────────────────────
log "Setting up Workload Identity Pool ${POOL_ID}..."
if ! gcloud iam workload-identity-pools describe "$POOL_ID" \
    --location=global --project "$PROJECT" &>/dev/null; then
  gcloud iam workload-identity-pools create "$POOL_ID" \
    --location=global \
    --display-name="GitHub Actions CI/CD" \
    --project "$PROJECT" --quiet
  log "  Pool created."
else
  log "  Pool already exists — skipping."
fi

POOL_NAME=$(gcloud iam workload-identity-pools describe "$POOL_ID" \
  --location=global --project "$PROJECT" \
  --format="value(name)")

# ── 3. Create Workload Identity Provider ─────────────────────────────────────
log "Setting up Workload Identity Provider ${PROVIDER_ID}..."
if ! gcloud iam workload-identity-pools providers describe "$PROVIDER_ID" \
    --location=global --workload-identity-pool="$POOL_ID" \
    --project "$PROJECT" &>/dev/null; then
  gcloud iam workload-identity-pools providers create-oidc "$PROVIDER_ID" \
    --location=global \
    --workload-identity-pool="$POOL_ID" \
    --display-name="GitHub OIDC" \
    --issuer-uri="https://token.actions.githubusercontent.com" \
    --attribute-mapping="google.subject=assertion.sub,attribute.repository=assertion.repository,attribute.actor=assertion.actor" \
    --attribute-condition="assertion.repository == '${GITHUB_REPO}' && assertion.ref == 'refs/heads/main'" \
    --project "$PROJECT" --quiet
  log "  Provider created."
else
  gcloud iam workload-identity-pools providers update-oidc "$PROVIDER_ID" \
    --location=global \
    --workload-identity-pool="$POOL_ID" \
    --attribute-condition="assertion.repository == '${GITHUB_REPO}' && assertion.ref == 'refs/heads/main'" \
    --project "$PROJECT" --quiet
  log "  Provider restricted to ${GITHUB_REPO}:main."
fi

PROVIDER_NAME="${POOL_NAME}/providers/${PROVIDER_ID}"

# ── 4. Allow the GitHub repo to impersonate the SA ───────────────────────────
log "Binding GitHub repo ${GITHUB_REPO} to service account..."
gcloud iam service-accounts add-iam-policy-binding "${SA_EMAIL}" \
  --role="roles/iam.workloadIdentityUser" \
  --member="principalSet://iam.googleapis.com/${POOL_NAME}/attribute.repository/${GITHUB_REPO}" \
  --project "$PROJECT" --quiet

# ── 5. Print GitHub secrets to configure ─────────────────────────────────────
echo ""
echo "════════════════════════════════════════════════════════"
echo "  ✅  WIF setup complete. Add these GitHub secrets:"
echo "      (Settings → Secrets and variables → Actions → New repository secret)"
echo ""
echo "  GCP_PROJECT          = ${PROJECT}"
echo "  GCP_REGION           = ${REGION}"
echo "  WIF_PROVIDER         = ${PROVIDER_NAME}"
echo "  WIF_SERVICE_ACCOUNT  = ${SA_EMAIL}"
echo "════════════════════════════════════════════════════════"
