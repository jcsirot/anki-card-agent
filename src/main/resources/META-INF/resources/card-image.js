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

/** Release the current object URL, if any. Every file swap must go through here. */
function releasePreview() {
  if (previewUrl) URL.revokeObjectURL(previewUrl);
  previewUrl = null;
}

function setFile(file) {
  releasePreview();
  attachedFile = file ?? null;
  previewUrl   = attachedFile ? URL.createObjectURL(attachedFile) : null;
}

/** @returns {File|null} the image attached to the card, if any. */
export function getAttachedImage() {
  return attachedFile;
}

/** Drop the attached image and release its object URL. */
export function clearAttachedImage() {
  releasePreview();
  attachedFile = null;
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

  const fileInput = createEl('input', { type: 'file', accept: 'image/*', class: 'result-image-input' });
  section.appendChild(fileInput);

  const pickFile = () => fileInput.click();

  const render = () => {
    body.innerHTML = '';

    if (!attachedFile) {
      const addBtn = createEl('button', { class: 'result-image-add', type: 'button' }, '＋ Ajouter une image');
      addBtn.addEventListener('click', pickFile);
      body.appendChild(addBtn);
      return;
    }

    const thumb = createEl('img', { class: 'result-image-thumb', src: previewUrl, alt: attachedFile.name });
    const name  = createEl('span', { class: 'result-image-name' }, attachedFile.name);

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
    const file = fileInput.files?.[0];
    if (file) setFile(file);
    // Reset so picking the same file again still fires a change event
    fileInput.value = '';
    render();
  });

  render();
  return section;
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
