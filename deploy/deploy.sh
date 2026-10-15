#!/usr/bin/env bash
# Deploy anki-card-agent to Google Cloud Run.
#
# Prerequisites:
#   - gcloud CLI authenticated: gcloud auth login
#   - Docker running locally
#   - Required env vars set (see .env.example)
#
# Usage:
#   source .prod.env && bash deploy/deploy.sh

set -euo pipefail

# Auto-load .prod.env if present (variables are exported for child processes)
if [[ -f .prod.env ]]; then
  set -a; source .prod.env; set +a
fi

# ── Config ────────────────────────────────────────────────────────────────────
PROJECT="${GOOGLE_CLOUD_PROJECT:?Set GOOGLE_CLOUD_PROJECT}"
REGION="${GOOGLE_CLOUD_REGION:-europe-west1}"
SERVICE="anki-card-agent"
SA_NAME="${SERVICE}-sa"
SA_EMAIL="${SA_NAME}@${PROJECT}.iam.gserviceaccount.com"
REPO="${SERVICE}"
IMAGE="${REGION}-docker.pkg.dev/${PROJECT}/${REPO}/${SERVICE}"
CLOUD_RUN_MEMORY="${CLOUD_RUN_MEMORY:-2Gi}"
CLOUD_RUN_CPU="${CLOUD_RUN_CPU:-1}"
CLOUD_RUN_MAX_INSTANCES="${CLOUD_RUN_MAX_INSTANCES:-1}"
CLOUD_RUN_CONCURRENCY="${CLOUD_RUN_CONCURRENCY:-10}"

# Validate required secrets upfront
: "${GEMINI_API_KEY:?Set GEMINI_API_KEY}"
: "${GOOGLE_CLIENT_ID:?Set GOOGLE_CLIENT_ID}"
: "${GOOGLE_CLIENT_SECRET:?Set GOOGLE_CLIENT_SECRET}"
: "${ANKI_ALLOWED_EMAILS:?Set ANKI_ALLOWED_EMAILS}"
: "${MOKURO_BUCKET:?Set MOKURO_BUCKET to a globally unique bucket name}"
MOKURO_QUOTA_BYTES="${MOKURO_QUOTA_BYTES:-5368709120}"

log() { echo "▶ $*"; }

# ── 1. Enable required APIs ───────────────────────────────────────────────────
log "Enabling GCP APIs..."
gcloud services enable \
  run.googleapis.com \
  artifactregistry.googleapis.com \
  firestore.googleapis.com \
  storage.googleapis.com \
  secretmanager.googleapis.com \
  --project "$PROJECT" --quiet

# ── 2. Create dedicated service account ───────────────────────────────────────
log "Setting up service account ${SA_EMAIL}..."
if ! gcloud iam service-accounts describe "$SA_EMAIL" --project "$PROJECT" &>/dev/null; then
  gcloud iam service-accounts create "$SA_NAME" \
    --display-name="Anki Card Agent runtime SA" \
    --project "$PROJECT"
fi

# Grant Firestore access
gcloud projects add-iam-policy-binding "$PROJECT" \
  --member="serviceAccount:${SA_EMAIL}" \
  --role="roles/datastore.user" \
  --condition=None --quiet

# Grant Secret Manager read access
gcloud projects add-iam-policy-binding "$PROJECT" \
  --member="serviceAccount:${SA_EMAIL}" \
  --role="roles/secretmanager.secretAccessor" \
  --condition=None --quiet

# Create a private bucket for Mokuro objects if it does not exist yet.
if ! gcloud storage buckets describe "gs://${MOKURO_BUCKET}" --project "$PROJECT" &>/dev/null; then
  gcloud storage buckets create "gs://${MOKURO_BUCKET}" \
    --project "$PROJECT" \
    --location "$REGION" \
    --uniform-bucket-level-access \
    --public-access-prevention
fi
gcloud storage buckets update "gs://${MOKURO_BUCKET}" \
  --cors-file=deploy/mokuro-bucket-cors.json \
  --public-access-prevention
gcloud storage buckets add-iam-policy-binding "gs://${MOKURO_BUCKET}" \
  --member="serviceAccount:${SA_EMAIL}" \
  --role="roles/storage.objectUser" \
  --quiet

# ── 3. Initialize Firestore (native mode, if not yet created) ─────────────────
log "Ensuring Firestore database exists..."
gcloud firestore databases create \
  --location="${REGION}" \
  --project "$PROJECT" \
  --quiet 2>/dev/null || log "Firestore database already exists — skipping."

# ── 4. Create/update secrets in Secret Manager ────────────────────────────────
upsert_secret() {
  local secret_id="$1" value="$2"
  if ! gcloud secrets describe "$secret_id" --project "$PROJECT" &>/dev/null; then
    echo -n "$value" | gcloud secrets create "$secret_id" \
      --data-file=- --replication-policy=automatic --project "$PROJECT" --quiet
    log "  Created secret ${secret_id}"
  else
    local current
    current=$(gcloud secrets versions access latest \
      --secret "$secret_id" --project "$PROJECT" 2>/dev/null || echo "")
    if [[ "$current" == "$value" ]]; then
      log "  Unchanged secret ${secret_id} — skipping"
    else
      echo -n "$value" | gcloud secrets versions add "$secret_id" \
        --data-file=- --project "$PROJECT" --quiet
      log "  Updated secret ${secret_id}"
    fi
  fi
}

log "Syncing secrets to Secret Manager..."
upsert_secret "${SERVICE}-gemini-api-key"          "$GEMINI_API_KEY"
upsert_secret "${SERVICE}-google-client-id"        "$GOOGLE_CLIENT_ID"
upsert_secret "${SERVICE}-google-client-secret"    "$GOOGLE_CLIENT_SECRET"
upsert_secret "${SERVICE}-anki-allowed-emails"     "$ANKI_ALLOWED_EMAILS"
if [[ -n "${FLAGSMITH_SERVER_KEY:-}" ]]; then
  upsert_secret "${SERVICE}-flagsmith-server-key" "$FLAGSMITH_SERVER_KEY"
fi

# ── 5. Create Artifact Registry repository ────────────────────────────────────
log "Ensuring Artifact Registry repository exists..."
gcloud artifacts repositories create "$REPO" \
  --repository-format=docker \
  --location="$REGION" \
  --project "$PROJECT" \
  --quiet 2>/dev/null || log "Repository already exists — skipping."

gcloud auth configure-docker "${REGION}-docker.pkg.dev" --quiet

# ── 6. Build JAR + Docker image ───────────────────────────────────────────────
GIT_SHA=$(git rev-parse --short HEAD)
GIT_DIRTY=$(git status --porcelain | wc -l | tr -d ' ')
[[ "$GIT_DIRTY" -gt 0 ]] && GIT_TAG="${GIT_SHA}-dirty" || GIT_TAG="$GIT_SHA"

log "Building JAR (prod profile, commit ${GIT_TAG})..."
./mvnw clean package -DskipTests -q -Dquarkus.profile=prod

log "Building Docker image (tag: ${GIT_TAG})..."
docker build --platform linux/amd64 \
  -t "${IMAGE}:${GIT_TAG}" \
  -t "${IMAGE}:latest" \
  .

log "Pushing image to Artifact Registry..."
docker push "${IMAGE}:${GIT_TAG}"
docker push "${IMAGE}:latest"

# ── 7. Deploy to Cloud Run ────────────────────────────────────────────────────
log "Deploying to Cloud Run..."
RUN_SECRETS="\
GEMINI_API_KEY=${SERVICE}-gemini-api-key:latest,\
GOOGLE_CLIENT_ID=${SERVICE}-google-client-id:latest,\
GOOGLE_CLIENT_SECRET=${SERVICE}-google-client-secret:latest,\
ANKI_ALLOWED_EMAILS=${SERVICE}-anki-allowed-emails:latest"
if [[ -n "${FLAGSMITH_SERVER_KEY:-}" ]]; then
  RUN_SECRETS+=",FLAGSMITH_SERVER_KEY=${SERVICE}-flagsmith-server-key:latest"
fi
gcloud run deploy "$SERVICE" \
  --image "${IMAGE}:${GIT_TAG}" \
  --region "$REGION" \
  --platform managed \
  --allow-unauthenticated \
  --service-account "$SA_EMAIL" \
  --set-env-vars="GOOGLE_CLOUD_PROJECT=${PROJECT},MOKURO_BUCKET=${MOKURO_BUCKET},MOKURO_QUOTA_BYTES=${MOKURO_QUOTA_BYTES}" \
  --set-secrets="$RUN_SECRETS" \
  --memory="${CLOUD_RUN_MEMORY}" \
  --cpu="${CLOUD_RUN_CPU}" \
  --min-instances=0 \
  --max-instances="${CLOUD_RUN_MAX_INSTANCES}" \
  --concurrency="${CLOUD_RUN_CONCURRENCY}" \
  --timeout=60 \
  --project "$PROJECT" \
  --quiet

# ── 8. Print results ──────────────────────────────────────────────────────────
URL=$(gcloud run services describe "$SERVICE" \
  --region "$REGION" --project "$PROJECT" \
  --format="value(status.url)")

echo ""
echo "════════════════════════════════════════════════════════"
echo "  ✅  Deployed: ${URL}"
echo "════════════════════════════════════════════════════════"
echo ""
echo "  ⚠️  Add this URI to Google OAuth 2.0 authorized redirect URIs:"
echo "      ${URL}/"
echo ""
echo "  Google Console: https://console.cloud.google.com/apis/credentials"
echo "════════════════════════════════════════════════════════"
