// ── anki.js — browser-side AnkiConnect integration ───────────
// All communication with AnkiConnect (localhost:8765) happens here
// so the backend server can be deployed anywhere.

let _ankiConnectUrl = 'http://localhost:8765';

/**
 * Fetch AnkiConnect URL from the server config.
 * Call once on page load before using sendToAnki().
 */
export async function initAnki() {
  try {
    const res = await fetch('/api/anki/config');
    if (!res.ok) return;
    const cfg = await res.json();
    if (cfg.ankiConnectUrl) _ankiConnectUrl = cfg.ankiConnectUrl;
  } catch (e) {
    console.warn('[anki] Could not fetch config, using default URL:', _ankiConnectUrl);
  }
}

/**
 * Send an AnkiCard to Anki via AnkiConnect.
 * 1. Asks the server to build the AnkiConnect payload (field mapping, HTML rendering).
 * 2. POSTs the payload directly to AnkiConnect from the browser.
 *
 * @param {object} card  – the AnkiCard object (as returned by /api/cards)
 * @returns {Promise<number>} the new Anki note ID
 * @throws {Error} with a human-readable message on failure
 */
export async function sendToAnki(card) {
  // Step 1: server builds the AnkiConnect-ready payload
  const payloadRes = await fetch('/api/anki/note-payload', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(card),
  });

  if (!payloadRes.ok) {
    throw new Error(`Erreur serveur lors de la construction du payload (HTTP ${payloadRes.status})`);
  }

  const payload = await payloadRes.json();

  // Step 2: browser sends directly to AnkiConnect
  let ankiRes;
  try {
    ankiRes = await fetch(_ankiConnectUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    });
  } catch (networkErr) {
    const isCors = networkErr instanceof TypeError;
    throw new Error(
      isCors
        ? `Erreur CORS : AnkiConnect bloque les requêtes depuis cette origine. ` +
          `Dans Anki → Outils → Add-ons → AnkiConnect → Config, ` +
          `ajoutez "${location.origin}" à "webCorsOriginList" puis redémarrez Anki.`
        : `Impossible de joindre AnkiConnect (${_ankiConnectUrl}). ` +
          `Vérifiez qu'Anki est ouvert et que l'extension AnkiConnect est installée.`
    );
  }

  if (!ankiRes.ok) {
    throw new Error(`AnkiConnect a répondu HTTP ${ankiRes.status}`);
  }

  const ankiData = await ankiRes.json();
  if (ankiData.error) {
    throw new Error(`AnkiConnect : ${ankiData.error}`);
  }

  return ankiData.result; // note ID (number)
}
