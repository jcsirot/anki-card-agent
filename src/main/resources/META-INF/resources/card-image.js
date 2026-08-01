import { prepareImage, formatSize } from './image-file.js';

// ── card-image.js — optional image attached to the generated card ──
// The image is held here as a File object and never travels through the server:
// it is encoded into the AnkiConnect payload by the browser at send time.
//
// It is deliberately kept out of the AnkiCard object built by app.js, which is
// serialized into history.state on every step: a multi-megabyte base64 string
// would exceed the browser's history state size limit and break navigation.
// Living in module state also means the image survives back/forward navigation
// but is dropped on a real page reload, which is the intended lifecycle.

let attachedFile = null;
let previewUrl   = null;
let imageMeta    = null;  // { resized, width, height } of the attached image
let errorMessage = null;
let busy         = false;

// The section is rebuilt on every renderResult(); these point at the live one so
// the document-level paste handler can refresh it without being re-registered.
let activeSection = null;
let activeRender  = null;

/** Release the current object URL, if any. Every file swap must go through here. */
function releasePreview() {
  if (previewUrl) URL.revokeObjectURL(previewUrl);
  previewUrl = null;
}

/**
 * Single entry point for the three acquisition paths: picker, paste and drop.
 * Validation and downscaling happen in image-file.js; a refused file leaves any
 * previously attached image untouched and only surfaces a message.
 */
async function attachImageFile(file) {
  if (!file || busy) return;

  errorMessage = null;
  busy = true;
  activeRender?.();

  try {
    const { file: prepared, resized, width, height } = await prepareImage(file);
    releasePreview();
    attachedFile = prepared;
    previewUrl   = URL.createObjectURL(prepared);
    imageMeta    = { resized, width, height };
  } catch (err) {
    errorMessage = err.message;
  } finally {
    busy = false;
    activeRender?.();
  }
}

/** @returns {File|null} the image attached to the card, if any. */
export function getAttachedImage() {
  return attachedFile;
}

/** Drop the attached image and release its object URL. */
export function clearAttachedImage() {
  releasePreview();
  attachedFile = null;
  imageMeta    = null;
  errorMessage = null;
}

/**
 * Build the "Image" section of the card preview.
 * Rebuilt on every renderResult() call, and rehydrated from module state so an
 * image attached before a back/forward navigation is still shown afterwards.
 *
 * @returns {HTMLElement} the section element, ready to append to the result
 */
export function buildImageSection() {
  const section = createEl('div', { class: 'result-section result-image-section' });

  const header = createEl('div', { class: 'result-section-header' });
  header.appendChild(createEl('span', { class: 'result-label' }, 'Image'));
  section.appendChild(header);

  const body = createEl('div', { class: 'result-image-body' });
  section.appendChild(body);

  const errorEl = createEl('p', { class: 'error result-image-error hidden' });
  section.appendChild(errorEl);

  const fileInput = createEl('input', {
    type: 'file', accept: 'image/jpeg,image/png,image/webp', class: 'result-image-input',
  });
  section.appendChild(fileInput);

  const pickFile = () => fileInput.click();

  const renderError = () => {
    errorEl.textContent = errorMessage ?? '';
    errorEl.classList.toggle('hidden', !errorMessage);
  };

  const render = () => {
    body.innerHTML = '';
    renderError();

    if (busy) {
      body.appendChild(createEl('span', { class: 'result-image-busy' }, '⏳ Traitement de l’image…'));
      return;
    }

    if (!attachedFile) {
      const addBtn = createEl('button', { class: 'result-image-add', type: 'button' }, '＋ Ajouter une image');
      addBtn.addEventListener('click', pickFile);
      const hint = createEl('span', { class: 'result-image-hint' }, 'ou glissez-la ici, ou collez-la (Ctrl+V)');
      body.append(addBtn, hint);
      return;
    }

    const thumb = createEl('img', {
      class: 'result-image-thumb', src: previewUrl, alt: attachedFile.name, title: 'Voir en grand',
    });
    thumb.addEventListener('click', openLightbox);

    // Downscaling is invisible on a 96px thumbnail — spell it out rather than
    // silently handing Anki a different image than the one that was picked.
    const label = imageMeta?.resized
      ? `${attachedFile.name} · ${imageMeta.width}×${imageMeta.height} · ${formatSize(attachedFile.size)}`
      : attachedFile.name;
    const name = createEl('span', { class: 'result-image-name' }, label);

    const replaceBtn = createEl('button', { class: 'btn-inline-edit', type: 'button', title: 'Remplacer' }, '✏️');
    replaceBtn.addEventListener('click', pickFile);

    const deleteBtn = createEl('button', { class: 'btn-inline-delete', type: 'button', title: 'Supprimer' }, '×');
    deleteBtn.addEventListener('click', () => {
      clearAttachedImage();
      render();
    });

    body.append(thumb, name, replaceBtn, deleteBtn);
  };

  fileInput.addEventListener('change', () => {
    attachImageFile(fileInput.files?.[0]);
    // Reset so picking the same file again still fires a change event
    fileInput.value = '';
  });

  enableDropZone(body);

  activeSection = section;
  activeRender  = render;
  render();
  return section;
}

/**
 * Turn the section body into a drop target.
 * dragenter/dragleave also fire when moving over child elements, so the visual
 * state is driven by a depth counter rather than by the events alone.
 */
function enableDropZone(body) {
  let depth = 0;

  const setDragging = on => body.classList.toggle('result-image-body--dragover', on);

  body.addEventListener('dragenter', e => {
    e.preventDefault();
    depth++;
    setDragging(true);
  });
  body.addEventListener('dragover', e => e.preventDefault());
  body.addEventListener('dragleave', () => {
    depth = Math.max(0, depth - 1);
    if (depth === 0) setDragging(false);
  });
  body.addEventListener('drop', e => {
    e.preventDefault();
    depth = 0;
    setDragging(false);
    attachImageFile(firstFile(e.dataTransfer));
  });
}

/**
 * Open the attached image full size in an overlay.
 * Closed by the close button, a click outside the image, or Escape; the key
 * listener is bound to the document only while the overlay is open.
 */
function openLightbox() {
  if (!attachedFile) return;

  const overlay = createEl('div', {
    class: 'image-lightbox', role: 'dialog', 'aria-modal': 'true', 'aria-label': attachedFile.name,
  });
  const img      = createEl('img', { class: 'image-lightbox__img', src: previewUrl, alt: attachedFile.name });
  const closeBtn = createEl('button', {
    class: 'image-lightbox__close', type: 'button', title: 'Fermer', 'aria-label': 'Fermer',
  }, '✕');

  const close = () => {
    document.removeEventListener('keydown', onKeydown);
    overlay.remove();
  };
  const onKeydown = e => { if (e.key === 'Escape') close(); };

  // Clicking the image itself must not close the overlay
  overlay.addEventListener('click', e => { if (e.target !== img) close(); });
  document.addEventListener('keydown', onKeydown);

  overlay.append(img, closeBtn);
  document.body.appendChild(overlay);
  closeBtn.focus();
}

// ── Clipboard & drag guards, registered once for the whole module ──

// Ctrl+V anywhere on the page attaches the image, as long as the section is on
// screen and the caret is not in a text field — pasting text must keep working.
document.addEventListener('paste', e => {
  if (!activeSection?.isConnected) return;
  if (isTextEntry(e.target)) return;

  const file = firstFile(e.clipboardData);
  if (!file) return;

  e.preventDefault();
  attachImageFile(file);
});

// Without this, a file dropped next to the zone is opened by the browser, which
// navigates away and destroys the generated card.
document.addEventListener('dragover', e => e.preventDefault());
document.addEventListener('drop', e => e.preventDefault());

// ── Helpers ───────────────────────────────────────────────────

function isTextEntry(target) {
  return target instanceof Element && !!target.closest('input, textarea, [contenteditable]');
}

/**
 * First file in a DataTransfer, from either a paste or a drop.
 * The type is not filtered here on purpose: prepareImage() rejects unsupported
 * files with a message, which beats a drop that silently does nothing.
 * Falls back to `items`, which is the only place Safari has historically exposed
 * a pasted image.
 */
function firstFile(dataTransfer) {
  if (!dataTransfer) return null;

  const fromFiles = [...(dataTransfer.files ?? [])][0];
  if (fromFiles) return fromFiles;

  return [...(dataTransfer.items ?? [])]
    .filter(item => item.kind === 'file')
    .map(item => item.getAsFile())
    .find(Boolean) ?? null;
}

// ── DOM helper ────────────────────────────────────────────────
function createEl(tag, attrs = {}, text = null) {
  const el = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs)) {
    if (k === 'class') el.className = v;
    else el.setAttribute(k, v);
  }
  if (text !== null) el.textContent = text;
  return el;
}
