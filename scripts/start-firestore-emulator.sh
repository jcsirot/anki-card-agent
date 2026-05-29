#!/usr/bin/env bash
# Start the Firestore emulator in the background and wait until it is ready.
# Used as a "Before launch" external tool in IntelliJ so Quarkus starts only
# after the emulator is accepting connections.

set -euo pipefail

EMULATOR_HOST="127.0.0.1"
EMULATOR_PORT="8181"
PROJECT="anki-card-agent-local"
MAX_WAIT=60  # seconds

# If the emulator is already running, do nothing.
if curl -sf "http://${EMULATOR_HOST}:${EMULATOR_PORT}" > /dev/null 2>&1; then
  echo "[firestore-emulator] Already running on ${EMULATOR_HOST}:${EMULATOR_PORT}"
  exit 0
fi

echo "[firestore-emulator] Starting..."
firebase emulators:start --only firestore --project "${PROJECT}" \
  > /tmp/firebase-emulator.log 2>&1 &

echo "[firestore-emulator] Waiting for port ${EMULATOR_PORT}..."
elapsed=0
until curl -sf "http://${EMULATOR_HOST}:${EMULATOR_PORT}" > /dev/null 2>&1; do
  if [ "$elapsed" -ge "$MAX_WAIT" ]; then
    echo "[firestore-emulator] ERROR: emulator did not start within ${MAX_WAIT}s"
    cat /tmp/firebase-emulator.log
    exit 1
  fi
  sleep 1
  elapsed=$((elapsed + 1))
done

echo "[firestore-emulator] Ready on ${EMULATOR_HOST}:${EMULATOR_PORT} (${elapsed}s)"
