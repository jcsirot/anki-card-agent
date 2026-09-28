// ── anki.js — browser-side AnkiConnect integration ───────────
// All communication with AnkiConnect (localhost:8765) happens here
// so the backend server can be deployed anywhere.

import { apiFetch } from './api-client.js';

let _ankiConnectUrl = 'http://localhost:8765';

// Note field AnkiConnect fills with the <img> tag when a picture is attached.
// Source of truth is AnkiFields.IMAGE server-side: renaming it there without
// updating this constant would silently stop images from reaching Anki.
const IMAGE_FIELD = 'Image';

/**
 * Fetch AnkiConnect URL from the server config.
 * Call once on page load before using sendToAnki().
 */
export async function initAnki() {
  try {
    const res = await apiFetch('/api/anki/config');
    if (!res.ok) return;
    const cfg = await res.json();
    if (cfg.ankiConnectUrl) _ankiConnectUrl = cfg.ankiConnectUrl;
  } catch (e) {
    console.warn('[anki] Could not fetch config, using default URL:', _ankiConnectUrl);
  }
}

/**
 * Send an AnkiCard to Anki via AnkiConnect.
 * 1. Asks the server to build the AnkiConnect payload (field mapping, HTML rendering,
 *    and deck name resolution from the user's saved config).
 * 2. POSTs the payload directly to AnkiConnect from the browser.
 *
 * @param {object} card  – the AnkiCard object (as returned by /api/cards)
 * @param {File|null} [image] – optional image to attach; AnkiConnect writes it to
 *                              collection.media and fills the Image field itself
 * @returns {Promise<number>} the new Anki note ID
 * @throws {Error} with a human-readable message on failure
 */
export async function sendToAnki(card, image = null) {
  // Step 1: server builds the AnkiConnect-ready payload (deck name resolved server-side)
  const payloadRes = await apiFetch('/api/anki/note-payload', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(card),
  });

  if (!payloadRes.ok) {
    throw new Error(`Erreur serveur lors de la construction du payload (HTTP ${payloadRes.status})`);
  }

  const payload = await payloadRes.json();

  // Step 2: attach the image, if any. The server leaves the Image field empty on
  // purpose — AnkiConnect stores the media file and fills the field itself.
  if (image) {
    payload.params.note.picture = [{
      data:     await toBase64(image),
      filename: mediaFilenameFor(image),
      fields:   [IMAGE_FIELD],
    }];
  }

  // Step 3: browser sends directly to AnkiConnect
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
          `1) Dans Anki → Outils → Add-ons → AnkiConnect Plus → Config, ajoutez "${location.origin}" à "webCorsOriginList" puis redémarrez Anki. ` +
          `2) Sur Brave : cliquez sur l'icône 🔒 dans la barre d'adresse → Paramètres du site → autorisez "Apps on this device".`
        : `Impossible de joindre AnkiConnect (${_ankiConnectUrl}). ` +
          `Vérifiez qu'Anki est ouvert et que l'extension AnkiConnect Plus est installée.`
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

/**
 * Base64 payload of a file, without the `data:<type>;base64,` prefix.
 * Goes through FileReader rather than btoa(String.fromCharCode(...bytes)), which
 * blows the call stack on files of a few hundred kilobytes.
 *
 * @param {File} file
 * @returns {Promise<string>}
 */
function toBase64(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload  = () => resolve(String(reader.result).split(',', 2)[1] ?? '');
    reader.onerror = () => reject(new Error("Impossible de lire l'image à envoyer."));
    reader.readAsDataURL(file);
  });
}

/**
 * Unique name for the file in collection.media.
 * Anki indexes media by name, and a pasted image is almost always called
 * image.png — reusing it would make one card display another card's picture.
 *
 * @param {File} file
 * @returns {string}
 */
function mediaFilenameFor(file) {
  // WebP reaches here untouched when it was already small enough to skip
  // re-encoding, so the extension is derived from the type rather than assumed.
  const ext    = { 'image/png': 'png', 'image/webp': 'webp' }[file.type] ?? 'jpg';
  const unique = `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
  return `anki-card-agent-${unique}.${ext}`;
}

/**
 * Check whether the configured note type already exists in Anki.
 * Calls AnkiConnect modelNames and compares with the model name from server config.
 *
 * @param {string} modelName  – the expected note type name (from /api/anki/config)
 * @returns {Promise<boolean>} true if the model exists
 * @throws {Error} if AnkiConnect is unreachable
 */
export async function checkModelExists(modelName) {
  const res = await fetch(_ankiConnectUrl, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ action: 'modelNames', version: 6 }),
  });
  if (!res.ok) throw new Error(`AnkiConnect a répondu HTTP ${res.status}`);
  const data = await res.json();
  return Array.isArray(data.result) && data.result.includes(modelName);
}

/**
 * Create the Anki note type by asking the server for the createModel payload,
 * then sending it directly to AnkiConnect from the browser.
 *
 * @throws {Error} with a human-readable message on failure
 */
export async function createAnkiModel() {
  const payloadRes = await apiFetch('/api/anki/model-payload');
  if (!payloadRes.ok) {
    throw new Error(`Erreur serveur (HTTP ${payloadRes.status})`);
  }
  const payload = await payloadRes.json();

  let ankiRes;
  try {
    ankiRes = await fetch(_ankiConnectUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    });
  } catch {
    throw new Error(
      `Impossible de joindre AnkiConnect (${_ankiConnectUrl}). ` +
      `Vérifiez qu'Anki est ouvert avec l'extension AnkiConnect Plus.`
    );
  }

  const ankiData = await ankiRes.json();
  if (ankiData.error) throw new Error(`AnkiConnect : ${ankiData.error}`);
}

/**
 * Compute SHA-256 of a UTF-8 string and return the hex digest.
 * Uses the Web Crypto API (SubtleCrypto), available in all modern browsers.
 *
 * @param {string} str
 * @returns {Promise<string>} lowercase hex digest
 */
async function sha256hex(str) {
  const buf    = new TextEncoder().encode(str);
  const digest = await crypto.subtle.digest('SHA-256', buf);
  return Array.from(new Uint8Array(digest))
    .map(b => b.toString(16).padStart(2, '0'))
    .join('');
}

/**
 * Fetch the current template content from Anki for a given model.
 * Returns `null` if the model is not found or Anki is unreachable.
 *
 * @param {string} modelName
 * @returns {Promise<{front: string, back: string, css: string}|null>}
 */
export async function getAnkiModelTemplates(modelName) {
  let res;
  try {
    res = await fetch(_ankiConnectUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ action: 'findModelsByName', version: 6, params: { modelNames: [modelName] } }),
    });
  } catch {
    return null;
  }
  if (!res.ok) return null;
  const data = await res.json();
  if (!data.result || data.result.length === 0) return null;
  const model = data.result[0];
  const tmpl  = model.tmpls?.[0];
  if (!tmpl) return null;
  return { front: tmpl.qfmt ?? '', back: tmpl.afmt ?? '', css: model.css ?? '' };
}

/**
 * Compare server-side template hashes with what is currently stored in Anki.
 * Returns `true` if all three (front, back, css) match; `false` if any differ.
 * Throws if AnkiConnect is unreachable.
 *
 * @param {string} modelName
 * @returns {Promise<boolean>}
 */
export async function ankiTemplatesUpToDate(modelName) {
  const [serverHashes, ankiTemplates] = await Promise.all([
    apiFetch('/api/anki/template-hashes').then(r => r.ok ? r.json() : Promise.reject(new Error('server error'))),
    getAnkiModelTemplates(modelName),
  ]);
  if (!ankiTemplates) throw new Error('Anki non disponible ou type de note introuvable');
  const [frontHash, backHash, cssHash] = await Promise.all([
    sha256hex(ankiTemplates.front.trim()),
    sha256hex(ankiTemplates.back.trim()),
    sha256hex(ankiTemplates.css.trim()),
  ]);
  return frontHash === serverHashes.front
      && backHash  === serverHashes.back
      && cssHash   === serverHashes.css;
}

/**
 * Update the Anki note type templates and CSS to the server-side versions.
 * Fetches the update payloads from the server and sends them to AnkiConnect.
 *
 * @throws {Error} on server or AnkiConnect failure
 */
export async function updateAnkiTemplates() {
  const payloadsRes = await apiFetch('/api/anki/template-update-payloads');
  if (!payloadsRes.ok) throw new Error(`Erreur serveur (HTTP ${payloadsRes.status})`);
  const { updateTemplates, updateStyling } = await payloadsRes.json();

  for (const payload of [updateTemplates, updateStyling]) {
    let ankiRes;
    try {
      ankiRes = await fetch(_ankiConnectUrl, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      });
    } catch {
      throw new Error(`Impossible de joindre AnkiConnect (${_ankiConnectUrl}).`);
    }
    const data = await ankiRes.json();
    if (data.error) throw new Error(`AnkiConnect : ${data.error}`);
  }

  // Verify via modelTemplates (different code path than findModelsByName)
  const modelName = updateTemplates.params.model.name;
  const verifyRes = await fetch(_ankiConnectUrl, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ action: 'modelTemplates', version: 6, params: { modelName } }),
  });
  const verifyData = await verifyRes.json();
  console.debug('[anki] modelTemplates after update:', verifyData.result?.['Card 1']?.Front?.slice(0, 120));
}
