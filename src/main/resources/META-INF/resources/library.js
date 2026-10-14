import { apiFetch } from './api-client.js';
import { parseMokuro } from './mokuro-format.js';
import {
    beginMokuroUpload,
    cancelMokuroUpload,
    completeMokuroUpload,
    createMokuroUploadTarget,
    deleteMokuroVolume,
    relativeDirectoryPath,
    getMokuroVolume,
    listMokuroVolumes,
    resolveMokuroVolumeFiles,
    scanDirectoryFiles,
    sha256Hex,
    supportsMokuroDirectoryImport,
    uploadMokuroFile,
} from './mokuro-store.js';
import {
    demoLibraryText,
    demoLibraryTextId,
    demoReaderDocument,
} from './help/modules/library-demo.js';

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
let mokuroPickBtnEl;
let mokuroFolderInputEl;
let mokuroStatusEl;
let mokuroQuotaEl;
let mokuroEmptyEl;
let mokuroListEl;
let mokuroImportListEl;
let deleteModalEl;
let deleteModalMessageEl;
let deleteCancelBtnEl;
let deleteConfirmBtnEl;
let toastEl;
let pendingDeleteText = null;
let toastTimerId = null;
let selectedMokuroVolumes = [];
let tutorialDemoActive = false;
let tutorialDemoStage = null;
let tutorialDemoSnapshot = null;
let libraryRefreshVersion = 0;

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
    mokuroPickBtnEl = document.getElementById('library-mokuro-pick-btn');
    mokuroFolderInputEl = document.getElementById('library-mokuro-folder-input');
    mokuroStatusEl = document.getElementById('library-mokuro-status');
    mokuroQuotaEl = document.getElementById('library-mokuro-quota');
    mokuroEmptyEl = document.getElementById('library-mokuro-empty');
    mokuroListEl = document.getElementById('library-mokuro-list');
    mokuroImportListEl = document.getElementById('library-mokuro-import-list');
    deleteModalEl = document.getElementById('library-delete-modal');
    deleteModalMessageEl = document.getElementById('library-delete-modal-message');
    deleteCancelBtnEl = document.getElementById('library-delete-cancel-btn');
    deleteConfirmBtnEl = document.getElementById('library-delete-confirm-btn');
    toastEl = document.getElementById('library-toast');

    fileInputEl.addEventListener('change', onFileSelected);
    importBtnEl.addEventListener('click', importSelectedFile);
    listEl.addEventListener('click', onLibraryListClick);
    mokuroPickBtnEl.addEventListener('click', chooseMokuroDirectory);
    mokuroFolderInputEl.addEventListener('change', onMokuroFolderSelected);
    mokuroImportListEl.addEventListener('click', onMokuroImportClick);
    mokuroListEl.addEventListener('click', onMokuroListClick);
    deleteCancelBtnEl.addEventListener('click', closeDeleteModal);
    deleteConfirmBtnEl.addEventListener('click', confirmDeleteText);
    document.addEventListener('tutorial:library-demo-start', beginLibraryTutorialDemo);
    document.addEventListener('tutorial:library-demo-stage', event => {
        setLibraryTutorialDemoStage(event.detail?.stage);
    });
    document.addEventListener('tutorial:library-demo-stop', endLibraryTutorialDemo);
    window.addEventListener('beforeunload', clearMokuroCoverUrls);
    deleteModalEl.addEventListener('click', event => {
        if (event.target === deleteModalEl && !deleteConfirmBtnEl.disabled) {
            closeDeleteModal();
        }
    });
    document.addEventListener('keydown', onDeleteModalKeyDown);

    initialized = true;
    if (!supportsMokuroDirectoryImport()) {
        mokuroPickBtnEl.disabled = true;
        showMokuroStatus('L’accès aux dossiers nécessaires n’est pas disponible dans ce navigateur.', true);
    }
}

export async function refreshLibrary() {
    if (!initialized) initLibrary();
    if (tutorialDemoActive) return;

    const requestVersion = ++libraryRefreshVersion;
    showLoading();
    try {
        const res = await apiFetch('/api/library/texts');
        if (!res.ok) {
            throw new Error("Impossible de charger la bibliothèque.");
        }
        const texts = await res.json();
        if (tutorialDemoActive || requestVersion !== libraryRefreshVersion) return;
        renderList(texts);
    } catch (err) {
        if (tutorialDemoActive || requestVersion !== libraryRefreshVersion) return;
        showError(err.message);
    }
}

export async function refreshMokuroLibrary() {
    if (!initialized) initLibrary();
    try {
        const library = await listMokuroVolumes();
        renderMokuroList(library.volumes);
        const availableBytes = Math.max(0, library.quotaBytes - library.usedBytes - library.reservedBytes);
        mokuroQuotaEl.textContent = `Espace utilisé : ${formatMokuroBytes(library.usedBytes)} / ${formatMokuroBytes(library.quotaBytes)}`
            + (library.reservedBytes > 0
                ? ` · ${formatMokuroBytes(library.reservedBytes)} réservés aux imports en cours`
                : '')
            + ` · Disponible : ${formatMokuroBytes(availableBytes)}`;
    } catch (err) {
        showMokuroStatus(err.message || 'Impossible de charger les volumes Mokuro.', true);
    }
}

async function importSelectedFile() {
    if (tutorialDemoActive) {
        setLibraryTutorialDemoStage('imported');
        return;
    }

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

        const res = await apiFetch('/api/library/texts', {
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

function showMokuroStatus(message, isError) {
    mokuroStatusEl.textContent = isError ? `Erreur : ${message}` : message;
    mokuroStatusEl.classList.toggle('library-status--error', isError);
    mokuroStatusEl.classList.remove('hidden');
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
    const textId = escapeHtml(text.id || '');
    const date = formatDate(text.createdAt);
    const tags = renderTags(text.tags);

    return `
        <article class="library-item" data-id="${textId}">
            <h3 class="library-item-title">${title}</h3>
            <div class="library-item-meta">Ajouté le ${date}</div>
            ${tags}
            <div class="library-item-actions">
                <button class="btn-secondary btn-sm library-open-btn" data-open-id="${textId}">
                    Lire
                </button>
                <button
                    class="btn-sm library-delete-btn"
                    data-delete-id="${textId}"
                    data-delete-title="${title}"
                    title="Supprimer ce document"
                    aria-label="Supprimer ${title}"
                >
                    🗑️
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

async function onLibraryListClick(event) {
    const openBtn = event.target.closest('[data-open-id]');
    if (openBtn) {
        const textId = openBtn.dataset.openId;
        if (!textId) return;
        if (tutorialDemoActive) {
            if (textId === demoLibraryTextId) openTutorialDemoText();
            return;
        }
        await openLibraryTextInReader(textId, openBtn);
        return;
    }

    const deleteBtn = event.target.closest('[data-delete-id]');
    if (!deleteBtn) return;
    if (tutorialDemoActive) return;
    openDeleteModal(deleteBtn);
}

function beginLibraryTutorialDemo() {
    if (tutorialDemoActive) return;
    tutorialDemoActive = true;
    tutorialDemoStage = null;
    libraryRefreshVersion++;
    tutorialDemoSnapshot = {
        fileName: fileNameEl.textContent,
        fileInputDisabled: fileInputEl.disabled,
        title: titleInputEl.value,
        tags: tagsInputEl.value,
        importDisabled: importBtnEl.disabled,
        importButtonText: importBtnEl.textContent,
        importStatusText: importStatusEl.textContent,
        importStatusClassName: importStatusEl.className,
        errorText: errorEl.textContent,
        errorClassName: errorEl.className,
        emptyClassName: emptyEl.className,
        listHtml: listEl.innerHTML,
        listClassName: listEl.className,
    };

    loadingEl.classList.add('hidden');
    errorEl.classList.add('hidden');
    fileInputEl.disabled = true;
    fileNameEl.textContent = demoLibraryText.fileName;
    titleInputEl.value = demoLibraryText.title;
    tagsInputEl.value = demoLibraryText.tags.join(', ');
    importBtnEl.disabled = false;
    showImportStatus('Fichier d’exemple simulé — aucun fichier ne sera envoyé.', false);
}

function setLibraryTutorialDemoStage(stage) {
    if (!tutorialDemoActive || !stage || stage === tutorialDemoStage) return;
    tutorialDemoStage = stage;

    if (stage === 'file-selected') {
        emptyEl.className = tutorialDemoSnapshot.emptyClassName;
        errorEl.textContent = tutorialDemoSnapshot.errorText;
        errorEl.className = tutorialDemoSnapshot.errorClassName;
        listEl.innerHTML = tutorialDemoSnapshot.listHtml;
        listEl.className = tutorialDemoSnapshot.listClassName;
        showImportStatus('Fichier d’exemple simulé — aucun fichier ne sera envoyé.', false);
        return;
    }

    if (stage === 'imported' || stage === 'reader') {
        renderList([demoLibraryText]);
        showImportStatus('Texte ajouté pour la démonstration uniquement.', false);
    }
    if (stage === 'reader') {
        openTutorialDemoText();
    }
}

function openTutorialDemoText() {
    const payload = {
        textId: demoLibraryTextId,
        title: demoLibraryText.title,
        content: demoLibraryText.content,
        tags: demoLibraryText.tags,
        tutorialDemo: true,
        tutorialDemoDoc: demoReaderDocument,
    };
    if (typeof window.__ankiOpenReaderTab === 'function') {
        window.__ankiOpenReaderTab(payload);
    } else {
        document.dispatchEvent(new CustomEvent('library:open-reader-text', {
            detail: payload,
        }));
    }
}

function endLibraryTutorialDemo() {
    if (!tutorialDemoActive || !tutorialDemoSnapshot) return;
    const snapshot = tutorialDemoSnapshot;
    tutorialDemoActive = false;
    tutorialDemoStage = null;
    tutorialDemoSnapshot = null;
    libraryRefreshVersion++;

    fileNameEl.textContent = snapshot.fileName;
    fileInputEl.disabled = snapshot.fileInputDisabled;
    titleInputEl.value = snapshot.title;
    tagsInputEl.value = snapshot.tags;
    importBtnEl.disabled = snapshot.importDisabled;
    importBtnEl.textContent = snapshot.importButtonText;
    importStatusEl.textContent = snapshot.importStatusText;
    importStatusEl.className = snapshot.importStatusClassName;
    showLoading();
    refreshLibrary();
}

async function chooseMokuroDirectory() {
    if (!supportsMokuroDirectoryImport()) {
        showMokuroStatus('La sélection de dossiers n’est pas disponible dans ce navigateur.', true);
        return;
    }

    mokuroPickBtnEl.disabled = true;
    showMokuroStatus('Analyse du dossier…', false);
    try {
        if (typeof window.showDirectoryPicker === 'function') {
            const directory = await window.showDirectoryPicker({ mode: 'read' });
            await inspectMokuroDirectory(await scanDirectoryFiles(directory));
        } else {
            showMokuroStatus('Sélectionnez le dossier contenant vos volumes Mokuro.', false);
            mokuroFolderInputEl.click();
        }
    } catch (err) {
        if (err?.name === 'AbortError') {
            showMokuroStatus('Sélection annulée.', false);
        } else {
            clearMokuroCoverUrls();
            selectedMokuroVolumes = [];
            renderMokuroImportList();
            showMokuroStatus(err.message || 'Impossible de lire ce dossier.', true);
        }
    } finally {
        mokuroPickBtnEl.disabled = false;
    }
}

async function onMokuroFolderSelected() {
    const files = [...(mokuroFolderInputEl.files || [])];
    mokuroFolderInputEl.value = '';
    if (files.length === 0) {
        showMokuroStatus('Sélection annulée.', false);
        return;
    }

    const directoryFiles = files.map(file => ({
        name: file.name,
        path: relativeDirectoryPath(file.webkitRelativePath) || file.name,
        file,
    }));
    try {
        await inspectMokuroDirectory(directoryFiles);
    } catch (err) {
        clearMokuroCoverUrls();
        selectedMokuroVolumes = [];
        renderMokuroImportList();
        showMokuroStatus(err.message || 'Impossible de lire ce dossier.', true);
    }
}

async function inspectMokuroDirectory(files) {
    const mokuroFiles = files.filter(file => file.name.toLowerCase().endsWith('.mokuro'));
    if (mokuroFiles.length === 0) {
        clearMokuroCoverUrls();
        selectedMokuroVolumes = [];
        renderMokuroImportList();
        showMokuroStatus('Aucun fichier .mokuro n’a été trouvé dans ce dossier.', true);
        return;
    }

    const library = await listMokuroVolumes();
    const existingHashes = new Set(
        (library.volumes || []).map(volume => volume.mokuroSha256).filter(Boolean)
    );
    const browserFiles = new Map(files.map(file => [file.path, file.file]));
    clearMokuroCoverUrls();
    selectedMokuroVolumes = [];
    for (const file of mokuroFiles) {
        let document;
        try {
            document = parseMokuro(await file.file.text(), file.path);
        } catch (err) {
            selectedMokuroVolumes.push({
                name: file.name,
                title: file.path,
                volume: '',
                mokuroPath: file.path,
                pageCount: 0,
                imageCount: 0,
                totalBytes: 0,
                files: [],
                status: 'error',
                error: err.message || 'Le fichier .mokuro est invalide.',
            });
            continue;
        }

        const resolvedFiles = resolveMokuroVolumeFiles(file.path, document, browserFiles);
        const coverFile = resolvedFiles.imagePaths.length > 0
            ? browserFiles.get(resolvedFiles.imagePaths[0])
            : null;
        const mokuroSha256 = await sha256Hex(file.file);
        selectedMokuroVolumes.push({
            name: file.name,
            title: document.title || document.volume || file.name,
            volume: document.volume,
            mokuroPath: file.path,
            mokuroSha256,
            alreadyInLibrary: existingHashes.has(mokuroSha256),
            pageCount: document.pages.length,
            imageCount: resolvedFiles.imagePaths.length,
            totalBytes: resolvedFiles.files.reduce((total, item) => total + item.file.size, 0),
            files: resolvedFiles.files,
            coverFile,
            coverUrl: null,
            status: resolvedFiles.missingPaths.length > 0 ? 'error' : 'ready',
            error: resolvedFiles.missingPaths.length > 0
                ? `${resolvedFiles.missingPaths.length} fichier(s) introuvable(s), dont ${resolvedFiles.missingPaths[0]}.`
                : '',
        });
    }

    selectedMokuroVolumes.sort((left, right) =>
        String(left.volume || left.title).localeCompare(String(right.volume || right.title), 'fr', { numeric: true })
    );
    renderMokuroImportList();
    const readyVolumes = selectedMokuroVolumes.filter(volume => volume.status === 'ready').length;
    showMokuroStatus(
        `${selectedMokuroVolumes.length} volume(s) détecté(s), ${readyVolumes} prêt(s) à importer.`,
        readyVolumes === 0
    );
}

function renderMokuroImportList() {
    if (selectedMokuroVolumes.length === 0) {
        mokuroImportListEl.classList.add('hidden');
        mokuroImportListEl.innerHTML = '';
        return;
    }

    const uploadInProgress = selectedMokuroVolumes.some(volume => volume.status === 'uploading');
    mokuroPickBtnEl.disabled = uploadInProgress;
    mokuroImportListEl.classList.remove('hidden');
    mokuroImportListEl.innerHTML = selectedMokuroVolumes.map((volume, index) => {
        const title = escapeHtml(volume.title);
        const label = escapeHtml(volume.volume || volume.name);
        const coverUrl = getMokuroCoverUrl(volume);
        const cover = coverUrl
            ? `<img class="mokuro-volume-cover" src="${escapeHtml(coverUrl)}" alt="Couverture de ${title}" loading="lazy" decoding="async">`
            : '<div class="mokuro-volume-cover mokuro-volume-cover--empty">Aucune image de couverture</div>';
        const duplicateBadge = volume.alreadyInLibrary
            ? '<span class="mokuro-library-badge">Déjà dans la bibliothèque</span>'
            : '';
        const details = volume.error
            ? `<p class="library-status library-status--error">${escapeHtml(volume.error)}</p>`
            : `<p class="library-item-meta">${volume.pageCount} pages · ${volume.imageCount} images · ${formatMokuroBytes(volume.totalBytes)}</p>`;
        const status = volume.status === 'uploaded'
            ? '<p class="library-item-meta">Importé dans la bibliothèque</p>'
            : volume.lastError
                ? `<p class="library-status library-status--error">${escapeHtml(volume.lastError)}</p>`
                : '';
        const buttonText = volume.status === 'uploading'
            ? 'Téléversement…'
            : volume.status === 'uploaded'
                ? 'Terminé'
                : volume.lastError
                    ? 'Réessayer'
                    : 'Importer';
        const disabled = volume.status === 'error' || volume.status === 'uploading'
            || volume.status === 'uploaded' || uploadInProgress;
        return `
            <article class="library-item mokuro-volume-card">
                ${cover}
                <div class="mokuro-volume-card-content">
                    <h3 class="library-item-title">${title}</h3>
                    <p class="library-item-meta">${label}</p>
                    ${duplicateBadge}
                    ${details}
                    ${status}
                    <button class="btn-secondary btn-sm" data-mokuro-import-index="${index}" ${disabled ? 'disabled' : ''}>
                        ${buttonText}
                    </button>
                </div>
            </article>
        `;
    }).join('');
}

function getMokuroCoverUrl(volume) {
    if (!volume.coverUrl && volume.coverFile) {
        volume.coverUrl = URL.createObjectURL(volume.coverFile);
    }
    return volume.coverUrl || '';
}

function clearMokuroCoverUrls() {
    for (const volume of selectedMokuroVolumes) {
        if (volume.coverUrl) {
            URL.revokeObjectURL(volume.coverUrl);
            volume.coverUrl = null;
        }
    }
}

async function onMokuroImportClick(event) {
    const button = event.target.closest('[data-mokuro-import-index]');
    if (!button) return;
    const index = Number.parseInt(button.dataset.mokuroImportIndex, 10);
    if (!Number.isInteger(index) || !selectedMokuroVolumes[index]) return;
    await importMokuroVolume(selectedMokuroVolumes[index]);
}

async function importMokuroVolume(volume) {
    if (volume.status !== 'ready') return;
    volume.status = 'uploading';
    volume.lastError = '';
    renderMokuroImportList();
    let uploadId = null;
    let volumeSaved = false;
    try {
        const totalBytes = volume.totalBytes;
        const session = await beginMokuroUpload(volume.mokuroPath, volume.files);
        uploadId = session.id;
        let uploadedBytes = 0;
        showMokuroStatus(`Import de ${volume.title} : 0 % (${formatMokuroBytes(totalBytes)} au total)…`, false);
        for (const file of volume.files) {
            const target = await createMokuroUploadTarget(uploadId, file.path);
            await uploadMokuroFile(target, file.file, (loaded, size) => {
                const percent = totalBytes === 0
                    ? 0
                    : Math.floor(((uploadedBytes + loaded) / totalBytes) * 100);
                showMokuroStatus(`Téléversement de ${volume.title} : ${percent} % (${formatMokuroBytes(uploadedBytes + loaded)} / ${formatMokuroBytes(totalBytes)})…`, false);
            });
            uploadedBytes += file.file.size;
        }

        const savedVolume = await completeMokuroUpload(uploadId);
        uploadId = null;
        volumeSaved = true;
        volume.status = 'uploaded';
        for (const candidate of selectedMokuroVolumes) {
            if (candidate.mokuroSha256 === savedVolume.mokuroSha256) {
                candidate.alreadyInLibrary = true;
            }
        }
        showMokuroStatus(`Volume ${volume.title} téléversé et validé.`, false);
        await refreshMokuroLibrary();
        renderMokuroImportList();
        openMokuroVolume(savedVolume);
    } catch (err) {
        let message = err.message || 'Impossible de téléverser ce volume Mokuro.';
        if (volumeSaved) {
            volume.status = 'uploaded';
        } else {
            volume.status = 'ready';
            if (uploadId) {
                try {
                    await cancelMokuroUpload(uploadId);
                } catch (cleanupError) {
                    volume.status = 'error';
                    message += ` Le nettoyage de l’import temporaire a aussi échoué : ${cleanupError.message}`;
                }
            }
        }
        volume.lastError = message;
        showMokuroStatus(message, true);
    } finally {
        renderMokuroImportList();
    }
}

function renderMokuroList(volumes) {
        if (!Array.isArray(volumes) || volumes.length === 0) {
            mokuroEmptyEl.classList.remove('hidden');
            mokuroListEl.classList.add('hidden');
            mokuroListEl.innerHTML = '';
            return;
        }

        mokuroEmptyEl.classList.add('hidden');
        mokuroListEl.classList.remove('hidden');
        mokuroListEl.innerHTML = volumes
            .sort((left, right) => String(left.title).localeCompare(String(right.title), 'fr'))
            .map(renderMokuroItem)
            .join('');
    }

    function renderMokuroItem(volume) {
        const title = escapeHtml(volume.title || volume.volume || 'Mokuro');
        const volumeId = escapeHtml(volume.id || '');
        const path = escapeHtml(volume.mokuroPath || '');
        const page = Number.isInteger(volume.lastPage) ? volume.lastPage + 1 : 1;
        return `
            <article class="library-item" data-mokuro-id="${volumeId}">
                <h3 class="library-item-title">🖼️ ${title}</h3>
                <div class="library-item-meta">${path} · dernière page : ${page}</div>
                <div class="library-item-actions">
                    <button class="btn-secondary btn-sm library-mokuro-open-btn" data-mokuro-open-id="${volumeId}">
                        Lire
                    </button>
                    <button
                        class="btn-sm library-delete-btn"
                        data-mokuro-delete-id="${volumeId}"
                        data-delete-title="${title}"
                        title="Supprimer ce volume"
                        aria-label="Supprimer ${title}"
                    >
                        🗑️
                    </button>
                </div>
            </article>
        `;
    }

    async function onMokuroListClick(event) {
        const openBtn = event.target.closest('[data-mokuro-open-id]');
        if (openBtn) {
            const volumeId = openBtn.dataset.mokuroOpenId;
            try {
                const volume = await getMokuroVolume(volumeId);
                openMokuroVolume(volume);
            } catch (err) {
                showMokuroStatus(err.message || 'Impossible d’ouvrir ce volume Mokuro.', true);
            }
            return;
        }

        const deleteBtn = event.target.closest('[data-mokuro-delete-id]');
        if (!deleteBtn) return;
        const article = deleteBtn.closest('.library-item');
        const volumeId = deleteBtn.dataset.mokuroDeleteId;
        if (!volumeId || !article) return;

        pendingDeleteText = {
            kind: 'mokuro',
            textId: volumeId,
            title: deleteBtn.dataset.deleteTitle || 'Mokuro',
            article,
        };
        deleteModalMessageEl.textContent = `Supprimer le volume ${pendingDeleteText.title}`;
        deleteModalEl.classList.remove('hidden');
        deleteConfirmBtnEl.focus();
    }

    function openMokuroVolume(volume) {
        if (typeof window.__ankiOpenMokuroTab !== 'function') {
            showMokuroStatus('Le lecteur Mokuro n’est pas disponible.', true);
            return;
        }
        window.__ankiOpenMokuroTab(volume);
    }

async function openLibraryTextInReader(textId, openBtn) {
    if (!textId) return;

    const initialLabel = openBtn.textContent;
    openBtn.disabled = true;
    openBtn.textContent = '⏳ Ouverture…';
    showImportStatus('Ouverture du texte…', false);

    try {
        const res = await apiFetch(`/api/library/texts/${encodeURIComponent(textId)}`);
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

function openDeleteModal(deleteBtn) {
    const textId = deleteBtn.dataset.deleteId;
    const title = deleteBtn.dataset.deleteTitle || 'Sans titre';
    const article = deleteBtn.closest('.library-item');
    if (!textId || !article) return;

    pendingDeleteText = { textId, title, article };
    deleteModalMessageEl.textContent = `Supprimer le document ${title}`;
    deleteModalEl.classList.remove('hidden');
    deleteConfirmBtnEl.focus();
}

function closeDeleteModal() {
    pendingDeleteText = null;
    deleteModalEl.classList.add('hidden');
}

async function confirmDeleteText() {
    if (!pendingDeleteText) return;

    const { kind, textId, title, article } = pendingDeleteText;
    deleteConfirmBtnEl.disabled = true;
    deleteCancelBtnEl.disabled = true;

    try {
        if (kind === 'mokuro') {
            await deleteMokuroVolume(textId);
            article.remove();
            syncMokuroEmptyState();
            document.dispatchEvent(new CustomEvent('library:mokuro-deleted', {
                detail: { volumeId: textId },
            }));
            showToast(`Volume supprimé : ${title}`, false);
            closeDeleteModal();
            await refreshMokuroLibrary();
            return;
        }

        const res = await apiFetch(`/api/library/texts/${encodeURIComponent(textId)}`, {
            method: 'DELETE',
        });
        if (!res.ok) {
            throw new Error(await extractErrorMessage(res, 'Impossible de supprimer ce document.'));
        }

        article.remove();
        syncLibraryEmptyState();
        document.dispatchEvent(new CustomEvent('library:text-deleted', {
            detail: { textId },
        }));
        showToast(`Document supprimé : ${title}`, false);
        closeDeleteModal();
    } catch (err) {
        closeDeleteModal();
        showToast(err.message || 'Impossible de supprimer ce document.', true);
    } finally {
        deleteConfirmBtnEl.disabled = false;
        deleteCancelBtnEl.disabled = false;
    }
}

function syncLibraryEmptyState() {
    const hasItems = listEl.querySelector('.library-item');
    if (hasItems) {
        return;
    }
    listEl.classList.add('hidden');
    emptyEl.classList.remove('hidden');
}

function syncMokuroEmptyState() {
    const hasItems = mokuroListEl.querySelector('.library-item');
    if (hasItems) {
        return;
    }
    mokuroListEl.classList.add('hidden');
    mokuroEmptyEl.classList.remove('hidden');
}

function onDeleteModalKeyDown(event) {
    if (deleteModalEl.classList.contains('hidden')) return;
    if (event.key === 'Escape' && !deleteConfirmBtnEl.disabled) {
        closeDeleteModal();
    }
}

function showToast(message, isError) {
    if (!toastEl) return;
    toastEl.textContent = message;
    toastEl.classList.toggle('library-toast--error', isError);
    toastEl.classList.toggle('library-toast--success', !isError);
    toastEl.classList.remove('hidden');

    if (toastTimerId !== null) {
        clearTimeout(toastTimerId);
    }
    toastTimerId = window.setTimeout(() => {
        toastEl.classList.add('hidden');
        toastTimerId = null;
    }, 3000);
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

function formatMokuroBytes(bytes) {
    return `${new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 1 }).format(bytes / (1024 ** 3))} Go`;
}

function escapeHtml(text) {
    return String(text)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
}
