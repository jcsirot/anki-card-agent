import { apiFetch } from './api-client.js';
import { posLabel } from './reader-pos.js';
import { demoDictionaryEntries } from './help/modules/library-demo.js';

let readerInitialized = false;
let tutorialReaderSettingsSnapshot = null;

document.addEventListener('tutorial:library-demo-start', () => {
    const fontSize = document.getElementById('reader-font-size');
    const fontFamily = document.getElementById('reader-font-family');
    const furiganaToggle = document.getElementById('furigana-toggle');
    const writingModeToggle = document.getElementById('writing-mode-toggle');
    const settingsDrawer = document.getElementById('reader-settings-drawer');
    tutorialReaderSettingsSnapshot = {
        fontSize: Number.parseFloat(fontSize.value),
        fontFamily: fontFamily.value,
        furiganaEnabled: furiganaToggle.checked,
        isVertical: writingModeToggle.checked,
        settingsOpen: settingsDrawer.classList.contains('reader-settings-drawer--open'),
    };
});

document.addEventListener('tutorial:library-demo-stop', () => {
    if (!tutorialReaderSettingsSnapshot) return;
    document.dispatchEvent(new CustomEvent('reader:restore-tutorial-settings', {
        detail: tutorialReaderSettingsSnapshot,
    }));
    tutorialReaderSettingsSnapshot = null;
});

export function initReader() {
    if (readerInitialized) {
        return;
    }
    readerInitialized = true;

    const resultSection = document.getElementById('reader-result');
    const readerContent = document.getElementById('reader-content');
    const readerInner = document.getElementById('reader-inner');
    const readerTags = document.getElementById('reader-tags');
    const writingModeBtn = document.getElementById('writing-mode-toggle');
    const pagination = document.getElementById('reader-pagination');
    const prevBtn = document.getElementById('reader-prev');
    const nextBtn = document.getElementById('reader-next');
    const pageInfo = document.getElementById('reader-page-info');
    const settingsBtn = document.getElementById('reader-settings-btn');
    const settingsDrawer = document.getElementById('reader-settings-drawer');
    const fontSizeInput = document.getElementById('reader-font-size');
    const fontSizeValue = document.getElementById('reader-font-size-value');
    const fontFamilyInput = document.getElementById('reader-font-family');
    const furiganaToggle = document.getElementById('furigana-toggle');

    const readerStateByTab = new Map();
    const FONTS = {
        gothic: '"Hiragino Sans", "Noto Sans JP", sans-serif',
        mincho: '"Yu Mincho", "游明朝", "Noto Serif JP", serif',
    };

    let activeTabId = null;
    let currentDoc = null;
    let currentPage = 0;
    let totalPages = 1;
    let isVertical = false;
    let tutorialDemoTab = false;
    let paginationReflowScheduled = false;

    const scheduleVerticalPaginationReflow = () => {
        if (!isVertical || !currentDoc || resultSection.classList.contains('hidden')) return;
        if (paginationReflowScheduled) return;
        paginationReflowScheduled = true;
        requestAnimationFrame(() => {
            paginationReflowScheduled = false;
            resetPagination(currentPage);
        });
    };

    window.addEventListener('resize', scheduleVerticalPaginationReflow);
    if (typeof ResizeObserver !== 'undefined') {
        const resizeObserver = new ResizeObserver(() => {
            scheduleVerticalPaginationReflow();
        });
        resizeObserver.observe(readerContent);
        resizeObserver.observe(readerInner);
    }

    // ── Reader tab activation ──────────────────────────────────
    document.addEventListener('reader:activate-tab', async event => {
        const tabId = event?.detail?.tabId;
        if (!tabId) return;

        activeTabId = tabId;
        tutorialDemoTab = Boolean(event?.detail?.tutorialDemo);

        renderReaderTags(event?.detail?.tags || []);

        const cached = readerStateByTab.get(tabId);
        if (cached?.doc) {
            restoreState(cached);
            return;
        }

        const tutorialDemoDoc = event?.detail?.tutorialDemoDoc;
        if (tutorialDemoTab && tutorialDemoDoc) {
            currentDoc = tutorialDemoDoc;
            renderDocument(currentDoc);
            resultSection.classList.remove('hidden');
            setVerticalMode(writingModeBtn.checked, 0, false);
            persistState();
            return;
        }

        const text = event?.detail?.text;
        if (!text) {
            showError('Le texte est vide.');
            return;
        }
        await analyzeText(text);
    });

    // ── Settings drawer ───────────────────────────────────────
    settingsBtn.addEventListener('click', () => {
        const open = settingsDrawer.classList.toggle('reader-settings-drawer--open');
        settingsBtn.setAttribute('aria-expanded', open);
        settingsDrawer.setAttribute('aria-hidden', !open);
        scheduleVerticalPaginationReflow();
        persistState();
    });

    // Font size
    fontSizeInput.addEventListener('input', () => {
        applyFontSize(parseFloat(fontSizeInput.value));
        scheduleVerticalPaginationReflow();
        persistState();
    });

    // Font family
    fontFamilyInput.addEventListener('change', () => {
        applyFontFamily(fontFamilyInput.value);
        scheduleVerticalPaginationReflow();
        persistState();
    });

    // Furigana toggle
    furiganaToggle.addEventListener('change', () => {
        readerContent.classList.toggle('reader-content--no-furigana', !furiganaToggle.checked);
        scheduleVerticalPaginationReflow();
        persistState();
    });

    // Vertical/horizontal toggle
    writingModeBtn.addEventListener('change', () => {
        setVerticalMode(writingModeBtn.checked, 0);
    });

    // Pagination
    prevBtn.addEventListener('click', () => goToPage(currentPage - 1));
    nextBtn.addEventListener('click', () => goToPage(currentPage + 1));

    // Keyboard navigation
    document.addEventListener('keydown', e => {
        if (!isVertical || resultSection.classList.contains('hidden')) return;
        if (e.key === 'ArrowLeft') goToPage(currentPage + 1);
        if (e.key === 'ArrowRight') goToPage(currentPage - 1);
    });

    document.addEventListener('reader:close-tab', event => {
        const tabId = event.detail?.tabId;
        if (!tabId) return;
        readerStateByTab.delete(tabId);
        if (activeTabId !== tabId) return;
        activeTabId = null;
        currentDoc = null;
        tutorialDemoTab = false;
        resultSection.classList.add('hidden');
    });

    document.addEventListener('reader:restore-tutorial-settings', event => {
        const settings = event.detail;
        if (!settings) return;
        applyFontSize(settings.fontSize);
        applyFontFamily(settings.fontFamily);
        furiganaToggle.checked = settings.furiganaEnabled;
        readerContent.classList.toggle('reader-content--no-furigana', !settings.furiganaEnabled);
        settingsDrawer.classList.toggle('reader-settings-drawer--open', settings.settingsOpen);
        settingsBtn.setAttribute('aria-expanded', settings.settingsOpen);
        settingsDrawer.setAttribute('aria-hidden', !settings.settingsOpen);
        setVerticalMode(settings.isVertical, 0, false);
    });

    // Dictionary popup
    const dictPopup = document.getElementById('dict-popup');
    const dictWord = document.getElementById('dict-word');
    const dictPos = document.getElementById('dict-pos');
    const dictEntries = document.getElementById('dict-entries');

    readerInner.addEventListener('click', async e => {
        const token = e.target.closest('.reader-token');
        if (!token) return;
        e.stopPropagation();

        const baseForm = token.dataset.baseForm;
        const word = (!baseForm || baseForm === '*') ? token.dataset.surface : baseForm;
        const reading = token.dataset.reading ?? '';
        if (!word) return;

        document.querySelectorAll('.reader-token--active').forEach(el => el.classList.remove('reader-token--active'));
        token.classList.add('reader-token--active');

        dictWord.textContent = word;
        const posText = posLabel(token.dataset.pos);
        dictPos.textContent = posText ?? '';
        dictPos.classList.toggle('hidden', !posText);
        dictEntries.innerHTML = '<p class="dict-loading">Recherche…</p>';
        showPopup(token);

        if (tutorialDemoTab) {
            renderDictEntries(demoDictionaryEntries(word), word);
            return;
        }

        try {
            const params = new URLSearchParams({ word });
            if (reading) params.set('reading', reading);
            const res = await apiFetch(`/api/dictionary/lookup?${params}`);
            const entries = res.ok ? await res.json() : [];
            renderDictEntries(entries, word);
        } catch {
            dictEntries.innerHTML = '<p class="dict-empty">Erreur lors de la recherche.</p>';
        }
    });

    function showPopup(anchor) {
        dictPopup.classList.remove('hidden');

        const tokenRect = anchor.getBoundingClientRect();
        const popupW = dictPopup.offsetWidth;
        const popupH = dictPopup.offsetHeight;
        const margin = 8;

        let top = tokenRect.bottom + window.scrollY + margin;
        let left = tokenRect.left + window.scrollX;

        if (top + popupH > window.scrollY + window.innerHeight) {
            top = tokenRect.top + window.scrollY - popupH - margin;
        }
        left = Math.min(left, window.scrollX + window.innerWidth - popupW - margin);
        left = Math.max(left, window.scrollX + margin);

        dictPopup.style.top = `${top}px`;
        dictPopup.style.left = `${left}px`;
    }

    document.addEventListener('click', () => {
        dictPopup.classList.add('hidden');
        document.querySelectorAll('.reader-token--active').forEach(el => el.classList.remove('reader-token--active'));
    });
    dictPopup.addEventListener('click', e => e.stopPropagation());

    function renderDictEntries(entries, word) {
        if (entries.length === 0) {
            dictEntries.innerHTML = `<p class="dict-empty">Aucun résultat pour « ${escapeHtml(word)} ».</p>`;
            return;
        }
        const uniqueWords = [...new Set(entries.map(e => e.word))];
        if (uniqueWords.length === 1 && uniqueWords[0] !== word) {
            dictWord.textContent = uniqueWords[0];
        }
        dictEntries.innerHTML = entries.map(entry => `
            <div class="dict-entry">
                <div class="dict-entry-word">${escapeHtml(entry.word)}</div>
                ${renderAlternateForms(entry)}
                <div class="dict-reading">${entry.readings.map(escapeHtml).join('、')}</div>
                <ol class="dict-translations">
                    ${entry.translations.map(t => `<li>${escapeHtml(t)}</li>`).join('')}
                </ol>
            </div>`).join('');
    }

    function renderAlternateForms(entry) {
        if (!Array.isArray(entry.alternateWords) || entry.alternateWords.length === 0) {
            return '';
        }
        const alternateWords = [...new Set(entry.alternateWords
            .map(form => `${form ?? ''}`.trim())
            .filter(form => form && form !== entry.word))];
        if (alternateWords.length === 0) {
            return '';
        }
        return `<div class="dict-alternate-forms"><span class="dict-alternate-forms-label">Autres formes :</span> ${alternateWords.map(escapeHtml).join('、')}</div>`;
    }

    function restoreState(state) {
        currentDoc = state.doc;
        renderDocument(currentDoc);
        resultSection.classList.remove('hidden');

        applyFontSize(state.fontSize ?? 1.1);
        applyFontFamily(state.fontFamily ?? 'gothic');

        furiganaToggle.checked = state.furiganaEnabled ?? true;
        readerContent.classList.toggle('reader-content--no-furigana', !furiganaToggle.checked);

        const open = state.settingsOpen ?? false;
        settingsDrawer.classList.toggle('reader-settings-drawer--open', open);
        settingsBtn.setAttribute('aria-expanded', open);
        settingsDrawer.setAttribute('aria-hidden', !open);

        setVerticalMode(state.isVertical ?? false, state.currentPage ?? 0, false);
    }

    function persistState() {
        if (!activeTabId || !currentDoc) return;
        readerStateByTab.set(activeTabId, {
            doc: currentDoc,
            isVertical,
            currentPage,
            totalPages,
            fontSize: parseFloat(fontSizeInput.value),
            fontFamily: fontFamilyInput.value,
            furiganaEnabled: furiganaToggle.checked,
            settingsOpen: settingsDrawer.classList.contains('reader-settings-drawer--open'),
        });
    }

    function applyFontSize(size) {
        const value = Number.isFinite(size) ? Math.min(2.0, Math.max(0.8, size)) : 1.1;
        fontSizeInput.value = value.toFixed(1);
        const cssValue = `${value.toFixed(1)}rem`;
        readerContent.style.fontSize = cssValue;
        fontSizeValue.textContent = cssValue;
    }

    function applyFontFamily(key) {
        const value = FONTS[key] ? key : 'gothic';
        fontFamilyInput.value = value;
        readerContent.style.fontFamily = FONTS[value];
    }

    function setVerticalMode(vertical, desiredPage = 0, shouldPersist = true) {
        isVertical = Boolean(vertical);
        writingModeBtn.checked = isVertical;
        readerContent.classList.toggle('reader-content--vertical', isVertical);

        if (isVertical) {
            pagination.classList.remove('hidden');
            resetPagination(desiredPage, shouldPersist);
            return;
        }

        pagination.classList.add('hidden');
        readerInner.style.transform = '';
        currentPage = 0;
        totalPages = 1;
        pageInfo.textContent = '';
        prevBtn.disabled = true;
        nextBtn.disabled = true;
        if (shouldPersist) persistState();
    }

    function resetPagination(desiredPage = 0, shouldPersist = true) {
        requestAnimationFrame(() => {
            const containerW = readerContent.clientWidth;
            const contentW = readerInner.scrollWidth;
            totalPages = Math.max(1, Math.ceil(contentW / Math.max(1, containerW)));
            goToPage(desiredPage, shouldPersist);
        });
    }

    function goToPage(page, shouldPersist = true) {
        currentPage = Math.max(0, Math.min(page, totalPages - 1));
        applyPage();
        if (shouldPersist) persistState();
    }

    function applyPage() {
        const containerW = readerContent.clientWidth;
        readerInner.style.transform = `translateX(${currentPage * containerW}px)`;
        pageInfo.textContent = `${currentPage + 1} / ${totalPages}`;
        prevBtn.disabled = currentPage === 0;
        nextBtn.disabled = currentPage === totalPages - 1;
    }

    function renderDocument(doc) {
        readerInner.innerHTML = doc.paragraphs
            .map(para => `<p class="reader-paragraph">${para.sentences.map(renderSentence).join('')}</p>`)
            .join('');
    }

    function renderSentence(sentence) {
        return sentence.tokens.map(token => {
            const { surface, reading, baseForm, partOfSpeech } = token;
            const inner = (reading && reading !== surface && hasKanji(surface))
                ? `<ruby>${escapeHtml(surface)}<rt>${escapeHtml(reading)}</rt></ruby>`
                : escapeHtml(surface);
            const skip = partOfSpeech === '助詞' || partOfSpeech === '記号' || partOfSpeech === '補助記号';
            if (skip) return inner;
            const readingAttr = reading ? ` data-reading="${escapeHtml(reading)}"` : '';
            const posAttr = partOfSpeech ? ` data-pos="${escapeHtml(partOfSpeech)}"` : '';
            return `<span class="reader-token" data-surface="${escapeHtml(surface)}" data-base-form="${escapeHtml(baseForm ?? surface)}"${readingAttr}${posAttr}>${inner}</span>`;
        }).join('');
    }

    function showError(message) {
        readerInner.innerHTML = `<p class="error">Erreur : ${message}</p>`;
        resultSection.classList.remove('hidden');
    }

    function renderReaderTags(tags) {
        readerTags.innerHTML = '';
        if (!tags || tags.length === 0) {
            readerTags.classList.add('hidden');
            return;
        }
        for (const tag of tags) {
            const pill = document.createElement('span');
            pill.className = 'reader-tag';
            pill.textContent = tag;
            readerTags.appendChild(pill);
        }
        readerTags.classList.remove('hidden');
    }

    async function analyzeText(text) {
        resultSection.classList.add('hidden');

        try {
            const uploadRes = await apiFetch('/api/reader/upload', {
                method: 'POST',
                headers: { 'Content-Type': 'text/plain; charset=utf-8' },
                body: text,
            });
            if (!uploadRes.ok) throw new Error('Upload failed');
            const { id } = await uploadRes.json();

            const analyzeRes = await apiFetch(`/api/reader/${id}`);
            if (!analyzeRes.ok) throw new Error('Analysis failed');
            const doc = await analyzeRes.json();

            currentDoc = doc;
            renderDocument(doc);
            resultSection.classList.remove('hidden');
            setVerticalMode(writingModeBtn.checked, 0, false);
            persistState();
        } catch (err) {
            showError(err.message);
        }
    }
}

function hasKanji(text) {
    return /[一-鿿㐀-䶿豈-﫿]/.test(text);
}

function escapeHtml(text) {
    return text
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;');
}
