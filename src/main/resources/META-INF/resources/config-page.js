// ── config-page.js — Config page UI logic ──────────────────────
// Handles open/close toggle, field population, and save via /api/user/config.

import { checkModelExists, createAnkiModel, ankiTemplatesUpToDate, updateAnkiTemplates } from './anki.js';
import { apiFetch } from './api-client.js';

// ── Toggle helpers ────────────────────────────────────────────
export function closeConfigPage() {
  document.getElementById('config-page').classList.add('hidden');
  document.getElementById('tab-content').classList.remove('hidden');
  document.getElementById('config-btn').classList.remove('auth-bar-icon-btn--active');
}

const MODEL_BTN_STATES = {
  checking: { text: '⏳ Vérification…',           icon: null,      cls: '',                   disabled: true,  title: 'Vérification en cours…'                    },
  ok:       { text: 'Type de note déjà créé',      icon: 'check',   cls: 'btn-model-setup--ok', disabled: true,  title: 'Le type de note existe déjà dans Anki'     },
  missing:  { text: 'Créer le type de note Anki',  icon: null,      cls: '',                   disabled: false, title: 'Cliquez pour créer le type de note dans Anki' },
  unavail:  { text: 'Anki non disponible',         icon: 'warning', cls: 'btn-model-setup--warn', disabled: true, title: 'Lancez Anki avec l\'extension AnkiConnect Plus'  },
  creating: { text: '⏳ Création…',               icon: null,      cls: '',                   disabled: true,  title: 'Création en cours…'                        },
};

const ICON_CHECK = `<svg xmlns="http://www.w3.org/2000/svg" width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polyline points="20 6 9 17 4 12"/></svg>`;
const ICON_WARN  = `<svg xmlns="http://www.w3.org/2000/svg" width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M10.29 3.86 1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z"/><line x1="12" y1="9" x2="12" y2="13"/><line x1="12" y1="17" x2="12.01" y2="17"/></svg>`;

function setModelBtnState(btn, state) {
  const s = MODEL_BTN_STATES[state];
  btn.disabled = s.disabled;
  btn.className = 'btn-model-setup' + (s.cls ? ' ' + s.cls : '');
  btn.title = s.title;
  const icon = s.icon === 'check' ? ICON_CHECK : s.icon === 'warning' ? ICON_WARN : '';
  btn.innerHTML = icon + (icon ? ' ' : '') + s.text;
}

const TMPL_BTN_STATES = {
  checking:  { text: '⏳ Vérification…',           icon: null,      cls: '',                       disabled: true,  title: 'Vérification en cours…'                               },
  uptodate:  { text: 'Templates à jour',            icon: 'check',   cls: 'btn-model-setup--ok',    disabled: true,  title: 'Les templates Anki correspondent à la version serveur' },
  outdated:  { text: 'Mettre à jour les templates', icon: null,      cls: '',                       disabled: false, title: 'Cliquez pour mettre à jour les templates dans Anki'   },
  updating:  { text: '⏳ Mise à jour…',             icon: null,      cls: '',                       disabled: true,  title: 'Mise à jour en cours…'                                },
  updated:   { text: 'Templates mis à jour',        icon: 'check',   cls: 'btn-model-setup--ok',    disabled: true,  title: 'Les templates ont été mis à jour avec succès'          },
  unavail:   { text: 'Anki non disponible',         icon: 'warning', cls: 'btn-model-setup--warn',  disabled: true,  title: 'Lancez Anki avec l\'extension AnkiConnect Plus'      },
  'no-model':{ text: 'Type de note inexistant',     icon: 'warning', cls: 'btn-model-setup--warn',  disabled: true,  title: 'Créez d\'abord le type de note'                       },
};

function setTmplBtnState(btn, state) {
  const s = TMPL_BTN_STATES[state];
  btn.disabled = s.disabled;
  btn.className = 'btn-model-setup' + (s.cls ? ' ' + s.cls : '');
  btn.title = s.title;
  const icon = s.icon === 'check' ? ICON_CHECK : s.icon === 'warning' ? ICON_WARN : '';
  btn.innerHTML = icon + (icon ? ' ' : '') + s.text;
}

async function refreshTemplateBtn(noteType) {
  const btn = document.getElementById('config-update-templates-btn');
  if (!noteType) { setTmplBtnState(btn, 'no-model'); return; }
  setTmplBtnState(btn, 'checking');
  try {
    const upToDate = await ankiTemplatesUpToDate(noteType);
    setTmplBtnState(btn, upToDate ? 'uptodate' : 'outdated');
  } catch {
    setTmplBtnState(btn, 'unavail');
  }
}

async function refreshModelBtn(noteType) {
  const btn = document.getElementById('config-create-model-btn');
  setModelBtnState(btn, 'checking');

  if (!noteType) {
    btn.disabled = true;
    btn.textContent = 'Type de note non configuré';
    return;
  }

  try {
    const exists = await checkModelExists(noteType);
    setModelBtnState(btn, exists ? 'ok' : 'missing');
  } catch {
    setModelBtnState(btn, 'unavail');
  }
}

async function refreshAnkiButtons() {
  let noteType;
  try {
    const res = await apiFetch('/api/anki/config');
    ({ noteType } = res.ok ? await res.json() : {});
    document.getElementById('config-model-name').textContent = noteType ?? '';
  } catch { /* ignore */ }

  await Promise.all([
    refreshModelBtn(noteType),
    refreshTemplateBtn(noteType),
  ]);
}

function openConfigPage() {
  // Load persisted user config from server before showing the page
  apiFetch('/api/user/config')
    .then(r => r.ok ? r.json() : {})
    .then(cfg => {
      document.getElementById('config-deck-name').value = cfg.deckName ?? '';
    })
    .catch(() => {});
  refreshAnkiButtons();
  document.getElementById('tab-content').classList.add('hidden');
  document.getElementById('config-page').classList.remove('hidden');
  document.getElementById('config-btn').classList.add('auth-bar-icon-btn--active');
}

// ── Event listeners ───────────────────────────────────────────
export function initConfigPage() {
  document.getElementById('config-btn').addEventListener('click', () => {
    const isConfig = !document.getElementById('config-page').classList.contains('hidden');
    isConfig ? closeConfigPage() : openConfigPage();
  });

  document.getElementById('config-close-btn').addEventListener('click', closeConfigPage);

  document.getElementById('config-create-model-btn').addEventListener('click', async () => {
    const btn = document.getElementById('config-create-model-btn');
    setModelBtnState(btn, 'creating');
    try {
      await createAnkiModel();
      setModelBtnState(btn, 'ok');
      // Templates were just created — re-check the update button
      const res = await apiFetch('/api/anki/config');
      const { noteType } = res.ok ? await res.json() : {};
      refreshTemplateBtn(noteType);
    } catch (err) {
      setModelBtnState(btn, 'missing');
      alert(`Erreur : ${err.message}`);
    }
  });

  document.getElementById('config-update-templates-btn').addEventListener('click', async () => {
    const btn = document.getElementById('config-update-templates-btn');
    setTmplBtnState(btn, 'updating');
    try {
      await updateAnkiTemplates();
      setTmplBtnState(btn, 'updated');
    } catch (err) {
      setTmplBtnState(btn, 'outdated');
      alert(`Erreur : ${err.message}`);
    }
  });

  document.getElementById('config-save-btn').addEventListener('click', async () => {
    const deckName = document.getElementById('config-deck-name').value.trim() || null;
    try {
      await apiFetch('/api/user/config', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ deckName }),
      });
    } catch (e) {
      console.warn('[config] Failed to save user config', e);
    }
    closeConfigPage();
  });
}
