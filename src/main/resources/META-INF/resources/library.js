let initialized = false;

let loadingEl;
let errorEl;
let emptyEl;
let listEl;
let fileInputEl;
let fileNameEl;
let titleInputEl;
let tagsInputEl;
let importBtnEl;
let importStatusEl;

const dateFormatter = new Intl.DateTimeFormat('fr-FR', {
    dateStyle: 'medium',
    timeStyle: 'short',
});

export function initLibrary() {
    if (initialized) return;

    loadingEl = document.getElementById('library-loading');
    errorEl = document.getElementById('library-error');
    emptyEl = document.getElementById('library-empty');
    listEl = document.getElementById('library-list');
    fileInputEl = document.getElementById('library-file-input');
    fileNameEl = document.getElementById('library-file-name');
    titleInputEl = document.getElementById('library-title-input');
    tagsInputEl = document.getElementById('library-tags-input');
    importBtnEl = document.getElementById('library-import-btn');
    importStatusEl = document.getElementById('library-import-status');

    fileInputEl.addEventListener('change', onFileSelected);
    importBtnEl.addEventListener('click', importSelectedFile);
    listEl.addEventListener('click', openLibraryTextInReader);

    initialized = true;
}

export async function refreshLibrary() {
    if (!initialized) initLibrary();

    showLoading();
    try {
        const res = await fetch('/api/library/texts');
        if (!res.ok) {
            throw new Error("Impossible de charger la bibliothèque.");
        }
        const texts = await res.json();
        renderList(texts);
    } catch (err) {
        showError(err.message);
    }
}

async function importSelectedFile() {
    const file = fileInputEl.files?.[0];
    if (!file) {
        showImportStatus('Veuillez sélectionner un fichier .txt.', true);
        return;
    }

    if (!isPlainTextFile(file)) {
        showImportStatus('Seuls les fichiers .txt sont acceptés.', true);
        return;
    }

    if (file.size > 1_048_576) {
        showImportStatus('Le fichier dépasse la taille maximale de 1 Mo.', true);
        return;
    }

    importBtnEl.disabled = true;
    const initialLabel = importBtnEl.textContent;
    importBtnEl.textContent = '⏳ Import…';
    showImportStatus("Import en cours…", false);

    try {
        const content = await file.text();
        const payload = {
            title: (titleInputEl.value || '').trim(),
            tags: parseTags(tagsInputEl.value),
            content,
            contentType: 'text/plain',
        };

        const res = await fetch('/api/library/texts', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload),
        });

        if (!res.ok) {
            throw new Error(await extractErrorMessage(res, "Impossible d'importer le texte."));
        }

        showImportStatus('Texte importé avec succès.', false);
        resetImportForm();
        await refreshLibrary();
    } catch (err) {
        showImportStatus(err.message || "Impossible d'importer le texte.", true);
    } finally {
        importBtnEl.disabled = !fileInputEl.files?.[0];
        importBtnEl.textContent = initialLabel;
    }
}

function showLoading() {
    loadingEl.classList.remove('hidden');
    errorEl.classList.add('hidden');
    emptyEl.classList.add('hidden');
    listEl.classList.add('hidden');
}

function showError(message) {
    loadingEl.classList.add('hidden');
    errorEl.textContent = `Erreur : ${message}`;
    errorEl.classList.remove('hidden');
    emptyEl.classList.add('hidden');
    listEl.classList.add('hidden');
}

function renderList(texts) {
    loadingEl.classList.add('hidden');
    errorEl.classList.add('hidden');

    if (!Array.isArray(texts) || texts.length === 0) {
        emptyEl.classList.remove('hidden');
        listEl.classList.add('hidden');
        listEl.innerHTML = '';
        return;
    }

    emptyEl.classList.add('hidden');
    listEl.classList.remove('hidden');
    listEl.innerHTML = texts.map(renderItem).join('');
}

function onFileSelected() {
    const file = fileInputEl.files?.[0];
    fileNameEl.textContent = file ? file.name : 'Choisir un fichier .txt…';
    importBtnEl.disabled = !file;
    if (file && !titleInputEl.value.trim()) {
        titleInputEl.value = filenameToTitle(file.name);
    }
}

function renderItem(text) {
    const title = escapeHtml(text.title || 'Sans titre');
    const date = formatDate(text.createdAt);
    const tags = renderTags(text.tags);

    return `
        <article class="library-item" data-id="${escapeHtml(text.id || '')}">
            <h3 class="library-item-title">${title}</h3>
            <div class="library-item-meta">Ajouté le ${date}</div>
            ${tags}
            <div class="library-item-actions">
                <button class="btn-secondary btn-sm library-open-btn" data-open-id="${escapeHtml(text.id || '')}">
                    Lire
                </button>
            </div>
        </article>
    `;
}

function renderTags(tags) {
    if (!Array.isArray(tags) || tags.length === 0) {
        return '<div class="library-item-tags-empty">Aucun tag</div>';
    }
    return `
        <div class="library-item-tags">
            ${tags.map(tag => `<span class="library-tag">${escapeHtml(tag)}</span>`).join('')}
        </div>
    `;
}

function filenameToTitle(filename) {
    const base = String(filename || '').replace(/\.[^.]+$/, '').trim();
    return base || 'Sans titre';
}

function parseTags(tagsRaw) {
    if (!tagsRaw) return [];
    const seen = new Set();
    const normalized = [];
    for (const rawTag of tagsRaw.split(',')) {
        const tag = rawTag.trim();
        if (!tag || seen.has(tag)) continue;
        seen.add(tag);
        normalized.push(tag);
    }
    return normalized;
}

function showImportStatus(message, isError) {
    importStatusEl.textContent = isError ? `Erreur : ${message}` : message;
    importStatusEl.classList.toggle('library-status--error', isError);
    importStatusEl.classList.remove('hidden');
}

async function openLibraryTextInReader(event) {
    const openBtn = event.target.closest('[data-open-id]');
    if (!openBtn) return;

    const textId = openBtn.dataset.openId;
    if (!textId) return;

    const initialLabel = openBtn.textContent;
    openBtn.disabled = true;
    openBtn.textContent = '⏳ Ouverture…';
    showImportStatus('Ouverture du texte…', false);

    try {
        const res = await fetch(`/api/library/texts/${encodeURIComponent(textId)}`);
        if (!res.ok) {
            throw new Error(await extractErrorMessage(res, 'Impossible d’ouvrir ce texte.'));
        }
        const text = await res.json();
        if (!text?.content) {
            throw new Error('Ce texte est vide.');
        }

        const payload = {
            textId: text.id || textId,
            title: text.title || 'Sans titre',
            content: text.content,
            tags: text.tags || [],
        };
        if (typeof window.__ankiOpenReaderTab === 'function') {
            window.__ankiOpenReaderTab(payload);
        } else {
            document.dispatchEvent(new CustomEvent('library:open-reader-text', {
                detail: payload,
            }));
        }
        importStatusEl.classList.add('hidden');
    } catch (err) {
        showImportStatus(err.message || 'Impossible d’ouvrir ce texte.', true);
    } finally {
        openBtn.disabled = false;
        openBtn.textContent = initialLabel;
    }
}

async function extractErrorMessage(response, fallback) {
    try {
        const body = await response.json();
        if (body?.error) {
            return body.error;
        }
    } catch {
        // Keep fallback
    }
    return fallback;
}

function resetImportForm() {
    fileInputEl.value = '';
    fileNameEl.textContent = 'Choisir un fichier .txt…';
    titleInputEl.value = '';
    tagsInputEl.value = '';
    importBtnEl.disabled = true;
}

function isPlainTextFile(file) {
    const name = (file.name || '').toLowerCase();
    return name.endsWith('.txt');
}

function formatDate(value) {
    if (!value) return 'date inconnue';
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) return 'date inconnue';
    return dateFormatter.format(date);
}

function escapeHtml(text) {
    return String(text)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
}
