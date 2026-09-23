import {
    MokuroFormatError,
    normalizeRelativePath,
    pageOverlayStyle,
    parseMokuro,
    resolveRelativePath,
} from './mokuro-format.js';
import {
    ensureDirectoryPermission,
    readLocalFile,
    updateLocalVolumePage,
} from './mokuro-store.js';

let initialized = false;

export function initMokuroReader() {
    if (initialized) return;
    initialized = true;

    const resultSection = document.getElementById('mokuro-reader-result');
    const statusEl = document.getElementById('mokuro-reader-status');
    const pageViewport = document.getElementById('mokuro-reader-page-viewport');
    const pageFrame = document.getElementById('mokuro-reader-page');
    const pageImage = document.getElementById('mokuro-reader-image');
    const overlayEl = document.getElementById('mokuro-reader-overlay');
    const pageInfo = document.getElementById('mokuro-reader-page-info');
    const prevBtn = document.getElementById('mokuro-reader-prev');
    const nextBtn = document.getElementById('mokuro-reader-next');
    const zoomOutBtn = document.getElementById('mokuro-reader-zoom-out');
    const zoomFitBtn = document.getElementById('mokuro-reader-zoom-fit');
    const zoomInBtn = document.getElementById('mokuro-reader-zoom-in');
    const zoomValue = document.getElementById('mokuro-reader-zoom-value');

    const stateByTab = new Map();
    let activeTabId = null;
    let renderSequence = 0;
    const minZoom = 0.5;
    const maxZoom = 3;
    const zoomStep = 0.25;

    document.addEventListener('mokuro:activate-tab', async event => {
        const tabId = event.detail?.tabId;
        const volume = event.detail?.volume;
        if (!tabId || !volume) return;

        activeTabId = tabId;
        let state = stateByTab.get(tabId);
        if (!state || state.volume.id !== volume.id) {
            state = {
                volume,
                document: null,
                currentPage: volume.lastPage ?? 0,
                objectUrl: null,
                zoom: 1,
            };
            stateByTab.set(tabId, state);
        } else {
            state.volume = volume;
        }

        if (!state.document) {
            await loadVolume(state);
        } else {
            await renderPage(state);
        }
    });

    document.addEventListener('mokuro:close-tab', event => {
        const tabId = event.detail?.tabId;
        const state = stateByTab.get(tabId);
        if (!state) return;
        revokePageUrl(state);
        stateByTab.delete(tabId);
    });

    prevBtn.addEventListener('click', () => changePage(-1));
    nextBtn.addEventListener('click', () => changePage(1));
    zoomOutBtn.addEventListener('click', () => changeZoom(-zoomStep));
    zoomFitBtn.addEventListener('click', () => setZoom(1));
    zoomInBtn.addEventListener('click', () => changeZoom(zoomStep));

    document.addEventListener('keydown', event => {
        if (mokuroReaderElIsHidden() || isTypingTarget(event.target)) return;
        if (event.key === 'ArrowLeft') {
            event.preventDefault();
            changePage(1);
        } else if (event.key === 'ArrowRight') {
            event.preventDefault();
            changePage(-1);
        } else if (event.key === '+' || event.key === '=') {
            event.preventDefault();
            changeZoom(zoomStep);
        } else if (event.key === '-') {
            event.preventDefault();
            changeZoom(-zoomStep);
        } else if (event.key === '0') {
            event.preventDefault();
            setZoom(1);
        }
    });

    const resizeObserver = typeof ResizeObserver === 'function'
        ? new ResizeObserver(() => {
            const state = stateByTab.get(activeTabId);
            if (state?.document) applyPageSize(state);
        })
        : null;
    if (resizeObserver) {
        resizeObserver.observe(pageViewport);
    } else {
        window.addEventListener('resize', () => {
            const state = stateByTab.get(activeTabId);
            if (state?.document) applyPageSize(state);
        });
    }

    async function loadVolume(state) {
        const sequence = ++renderSequence;
        showStatus('Ouverture du fichier Mokuro…');
        resultSection.classList.remove('hidden');

        try {
            if (state.volume.directoryHandle && !await ensureDirectoryPermission(state.volume.directoryHandle)) {
                throw new Error('L’accès au dossier local a été refusé.');
            }

            const mokuroFile = await readLocalFile(state.volume, state.volume.mokuroPath);
            const raw = await mokuroFile.text();
            state.document = parseMokuro(raw, state.volume.mokuroPath);
            state.currentPage = clampPage(state.currentPage, state.document.pages.length);
            if (sequence !== renderSequence) return;
            await renderPage(state);
        } catch (error) {
            if (sequence !== renderSequence) return;
            showError(formatOpenError(error));
        }
    }

    async function renderPage(state) {
        if (!state.document || state !== stateByTab.get(activeTabId)) return;

        const page = state.document.pages[state.currentPage];
        if (!page) {
            showError('La page demandée est introuvable.');
            return;
        }

        const sequence = ++renderSequence;
        showStatus(`Chargement de la page ${state.currentPage + 1}…`);
        clearPage();

        try {
            const imageFile = await readImageFile(state.volume, page.imgPath, state.document.volume);
            if (sequence !== renderSequence || state !== stateByTab.get(activeTabId)) return;

            state.objectUrl = URL.createObjectURL(imageFile);
            pageFrame.style.aspectRatio = `${page.imgWidth} / ${page.imgHeight}`;
            pageImage.alt = page.imgPath;
            pageImage.src = state.objectUrl;
            renderOverlays(page);
            state.page = page;
            applyPageSize(state);
            pageInfo.textContent = `${state.currentPage + 1} / ${state.document.pages.length}`;
            prevBtn.disabled = state.currentPage === 0;
            nextBtn.disabled = state.currentPage === state.document.pages.length - 1;
            updateZoomControls(state);
            statusEl.classList.add('hidden');
            resultSection.classList.remove('hidden');
            await updateLocalVolumePage(state.volume.id, state.currentPage);
        } catch (error) {
            if (sequence !== renderSequence) return;
            showError(formatPageError(error, page.imgPath));
        }
    }

    async function changePage(offset) {
        const state = stateByTab.get(activeTabId);
        if (!state?.document) return;
        const nextPage = state.currentPage + offset;
        if (nextPage < 0 || nextPage >= state.document.pages.length) return;
        state.currentPage = nextPage;
        await renderPage(state);
    }

    function changeZoom(delta) {
        const state = stateByTab.get(activeTabId);
        if (!state?.page) return;
        setZoom(state.zoom + delta);
    }

    function setZoom(value) {
        const state = stateByTab.get(activeTabId);
        if (!state?.page) return;
        state.zoom = Math.max(minZoom, Math.min(maxZoom, value));
        applyPageSize(state);
        updateZoomControls(state);
    }

    function applyPageSize(state) {
        if (!state.page) return;
        const ratio = state.page.imgWidth / state.page.imgHeight;
        const viewportTop = Math.max(0, pageViewport.getBoundingClientRect().top);
        const availableHeight = Math.max(240, window.innerHeight - viewportTop - 24);
        const fitScale = Math.min(
            pageViewport.clientWidth / state.page.imgWidth,
            availableHeight / state.page.imgHeight
        );
        const scale = Math.max(0.01, fitScale) * state.zoom;
        pageFrame.style.width = `${state.page.imgWidth * scale}px`;
        pageFrame.style.height = `${state.page.imgHeight * scale}px`;
        pageFrame.style.aspectRatio = `${ratio}`;
    }

    function updateZoomControls(state) {
        const percentage = Math.round(state.zoom * 100);
        zoomValue.textContent = `${percentage} %`;
        zoomOutBtn.disabled = state.zoom <= minZoom;
        zoomInBtn.disabled = state.zoom >= maxZoom;
        zoomFitBtn.disabled = state.zoom === 1;
    }

    function renderOverlays(page) {
        overlayEl.innerHTML = '';
        for (const block of page.blocks) {
            if (!block.text) continue;
            const blockEl = document.createElement('div');
            blockEl.className = `mokuro-block${block.vertical ? ' mokuro-block--vertical' : ''}`;
            const style = pageOverlayStyle(block, page);
            Object.assign(blockEl.style, style);
            for (const line of block.lines) {
                const lineEl = document.createElement('p');
                lineEl.textContent = line;
                blockEl.appendChild(lineEl);
            }
            overlayEl.appendChild(blockEl);
        }
    }

    function clearPage() {
        revokePageUrl(stateByTab.get(activeTabId));
        pageImage.removeAttribute('src');
        overlayEl.innerHTML = '';
    }

    function revokePageUrl(state) {
        if (!state?.objectUrl) return;
        URL.revokeObjectURL(state.objectUrl);
        state.objectUrl = null;
    }

    function showStatus(message) {
        statusEl.textContent = message;
        statusEl.classList.remove('hidden', 'mokuro-reader-status--error');
    }

    function showError(message) {
        statusEl.textContent = `Erreur : ${message}`;
        statusEl.classList.remove('hidden');
        statusEl.classList.add('mokuro-reader-status--error');
        pageInfo.textContent = '';
        prevBtn.disabled = true;
        nextBtn.disabled = true;
    }

    function formatOpenError(error) {
        if (error instanceof MokuroFormatError) return error.message;
        if (error?.name === 'NotAllowedError') return 'L’accès au dossier local a été refusé.';
        return 'Impossible d’ouvrir ce fichier Mokuro.';
    }

    function formatPageError(error, imagePath) {
        if (error?.message?.includes('introuvable')) {
            return `Image introuvable : ${imagePath}`;
        }
        return 'Impossible de charger l’image de cette page.';
    }

    function clampPage(page, pageCount) {
        return Math.max(0, Math.min(Number.isInteger(page) ? page : 0, pageCount - 1));
    }

    function mokuroReaderElIsHidden() {
        return document.getElementById('tab-mokuro-reader').classList.contains('hidden');
    }

    function isTypingTarget(target) {
        return target instanceof HTMLElement
            && (target.isContentEditable || ['INPUT', 'SELECT', 'TEXTAREA'].includes(target.tagName));
    }
}

async function readImageFile(volume, imagePath, volumeName) {
    const mokuroPath = normalizeRelativePath(volume.mokuroPath);
    const mokuroParts = mokuroPath.split('/');
    mokuroParts.pop();
    const mokuroDirectory = mokuroParts.join('/');
    const mokuroStem = mokuroPath.split('/').at(-1).replace(/\.mokuro$/i, '');
    const configuredVolume = normalizeRelativePath(volumeName);
    const volumeImagePath = [configuredVolume, imagePath].filter(Boolean).join('/');
    const candidates = [
        resolveRelativePath('', imagePath),
        resolveRelativePath(mokuroDirectory, imagePath),
        resolveRelativePath(configuredVolume, imagePath),
        resolveRelativePath(mokuroDirectory, volumeImagePath),
        resolveRelativePath(mokuroDirectory, [mokuroStem, imagePath].filter(Boolean).join('/')),
    ].filter(Boolean);

    const uniqueCandidates = [...new Set(candidates)];
    for (const candidate of uniqueCandidates) {
        try {
            return await readLocalFile(volume, candidate);
        } catch (error) {
            if (error?.name !== 'NotFoundError') {
                throw error;
            }
        }
    }
    throw new Error(`Image introuvable : ${imagePath}`);
}
