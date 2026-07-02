let readerInitialized = false;

export function initReader() {
    if (readerInitialized) {
        return;
    }
    readerInitialized = true;

    const fileInput      = document.getElementById('text-file-input');
    const fileNameLabel  = document.getElementById('file-name');
    const pasteBtn       = document.getElementById('paste-btn');
    const uploadBtn      = document.getElementById('upload-btn');
    const resultSection  = document.getElementById('reader-result');
    const readerContent  = document.getElementById('reader-content');
    const readerInner    = document.getElementById('reader-inner');
    const writingModeBtn  = document.getElementById('writing-mode-toggle');
    const pagination      = document.getElementById('reader-pagination');
    const prevBtn         = document.getElementById('reader-prev');
    const nextBtn         = document.getElementById('reader-next');
    const pageInfo        = document.getElementById('reader-page-info');
    const settingsBtn     = document.getElementById('reader-settings-btn');
    const settingsDrawer  = document.getElementById('reader-settings-drawer');
    const fontSizeInput   = document.getElementById('reader-font-size');
    const fontSizeValue   = document.getElementById('reader-font-size-value');
    const fontFamilyInput  = document.getElementById('reader-font-family');
    const furiganaToggle   = document.getElementById('furigana-toggle');

    let currentPage = 0;
    let totalPages  = 1;
    let isVertical  = false;
    let importedText = '';

    // ── File selection ────────────────────────────────────────
    fileInput.addEventListener('change', () => {
        const file = fileInput.files[0];
        importedText = '';
        fileNameLabel.textContent = file ? file.name : 'Choisir un fichier…';
        uploadBtn.disabled = !file;
    });

    pasteBtn.addEventListener('click', async () => {
        if (!navigator.clipboard || !navigator.clipboard.readText) {
            showError("Le navigateur n'autorise pas la lecture du presse-papiers.");
            return;
        }

        pasteBtn.disabled = true;
        const initialLabel = pasteBtn.textContent;
        pasteBtn.textContent = '⏳ Import…';

        try {
            const text = await navigator.clipboard.readText();
            if (!text || text.trim().length === 0) {
                throw new Error('Le presse-papiers est vide.');
            }

            importedText = text;
            fileInput.value = '';
            fileNameLabel.textContent = `Presse-papiers (${text.length} caractères)`;
            uploadBtn.disabled = false;
        } catch (err) {
            showError(err.message);
        } finally {
            pasteBtn.disabled = false;
            pasteBtn.textContent = initialLabel;
        }
    });

    // ── Upload & analyse ──────────────────────────────────────
    uploadBtn.addEventListener('click', async () => {
        const file = fileInput.files[0];
        const text = importedText || (file ? await file.text() : '');
        if (!text) return;
        await analyzeText(text);
    });

    document.addEventListener('reader:open-text', async event => {
        const text = event?.detail?.text;
        if (!text) return;
        importedText = '';
        fileInput.value = '';
        fileNameLabel.textContent = event?.detail?.sourceLabel || 'Bibliothèque';
        await analyzeText(text);
    });

    // ── Settings drawer ───────────────────────────────────────
    settingsBtn.addEventListener('click', () => {
        const open = settingsDrawer.classList.toggle('reader-settings-drawer--open');
        settingsBtn.setAttribute('aria-expanded', open);
        settingsDrawer.setAttribute('aria-hidden', !open);
    });

    // Font size
    fontSizeInput.addEventListener('input', () => {
        const val = `${parseFloat(fontSizeInput.value).toFixed(1)}rem`;
        readerContent.style.fontSize = val;
        fontSizeValue.textContent = val;
    });

    // Font family
    const FONTS = {
        gothic: '"Hiragino Sans", "Noto Sans JP", sans-serif',
        mincho: '"Yu Mincho", "游明朝", "Noto Serif JP", serif',
    };
    fontFamilyInput.addEventListener('change', () => {
        readerContent.style.fontFamily = FONTS[fontFamilyInput.value] ?? '';
    });

    // ── Furigana toggle ───────────────────────────────────────
    furiganaToggle.addEventListener('change', () => {
        readerContent.classList.toggle('reader-content--no-furigana', !furiganaToggle.checked);
    });

    // ── Vertical / horizontal toggle ──────────────────────────
    writingModeBtn.addEventListener('change', () => {
        isVertical = writingModeBtn.checked;
        readerContent.classList.toggle('reader-content--vertical', isVertical);

        if (isVertical) {
            pagination.classList.remove('hidden');
            resetPagination();
        } else {
            pagination.classList.add('hidden');
            readerInner.style.transform = '';
        }
    });

    // ── Pagination ────────────────────────────────────────────
    prevBtn.addEventListener('click', () => goToPage(currentPage - 1));
    nextBtn.addEventListener('click', () => goToPage(currentPage + 1));

    function resetPagination() {
        currentPage = 0;
        // Measure after layout settles
        requestAnimationFrame(() => {
            const containerW = readerContent.clientWidth;
            const contentW   = readerInner.scrollWidth;
            totalPages = Math.max(1, Math.ceil(contentW / containerW));
            applyPage();
        });
    }

    function goToPage(page) {
        currentPage = Math.max(0, Math.min(page, totalPages - 1));
        applyPage();
    }

    function applyPage() {
        const containerW = readerContent.clientWidth;
        // Vertical-rl columns grow leftward; translateX positive = shift right = next page
        readerInner.style.transform = `translateX(${currentPage * containerW}px)`;
        pageInfo.textContent = `${currentPage + 1} / ${totalPages}`;
        prevBtn.disabled = currentPage === 0;
        nextBtn.disabled = currentPage === totalPages - 1;
    }

    // ── Keyboard navigation ───────────────────────────────────
    document.addEventListener('keydown', e => {
        if (!isVertical || resultSection.classList.contains('hidden')) return;
        if (e.key === 'ArrowLeft')  goToPage(currentPage + 1); // left = next page in vertical-rl
        if (e.key === 'ArrowRight') goToPage(currentPage - 1);
    });

    // ── Dictionary popup ──────────────────────────────────────
    const dictPopup   = document.getElementById('dict-popup');
    const dictWord    = document.getElementById('dict-word');
    const dictEntries = document.getElementById('dict-entries');

    readerInner.addEventListener('click', async e => {
        const token = e.target.closest('.reader-token');
        if (!token) return;
        e.stopPropagation();

        const baseForm = token.dataset.baseForm;
        const word    = (!baseForm || baseForm === '*') ? token.dataset.surface : baseForm;
        const reading = token.dataset.reading ?? '';
        if (!word) return;

        document.querySelectorAll('.reader-token--active').forEach(el => el.classList.remove('reader-token--active'));
        token.classList.add('reader-token--active');

        dictWord.textContent = word;
        dictEntries.innerHTML = '<p class="dict-loading">Recherche…</p>';
        showPopup(token);

        try {
            const params = new URLSearchParams({ word });
            if (reading) params.set('reading', reading);
            const res = await fetch(`/api/dictionary/lookup?${params}`);
            const entries = res.ok ? await res.json() : [];
            renderDictEntries(entries, word);
        } catch {
            dictEntries.innerHTML = '<p class="dict-empty">Erreur lors de la recherche.</p>';
        }
    });

    function showPopup(anchor) {
        dictPopup.classList.remove('hidden');

        const tokenRect = anchor.getBoundingClientRect();
        const popupW    = dictPopup.offsetWidth;
        const popupH    = dictPopup.offsetHeight;
        const margin    = 8;

        // Prefer below the token, fallback above
        let top  = tokenRect.bottom + window.scrollY + margin;
        let left = tokenRect.left   + window.scrollX;

        if (top + popupH > window.scrollY + window.innerHeight) {
            top = tokenRect.top + window.scrollY - popupH - margin;
        }
        // Keep within viewport horizontally
        left = Math.min(left, window.scrollX + window.innerWidth - popupW - margin);
        left = Math.max(left, window.scrollX + margin);

        dictPopup.style.top  = `${top}px`;
        dictPopup.style.left = `${left}px`;
    }

    // Close popup on outside click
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
        // If results come from a reading fallback, surface the kanji form in the title
        const uniqueWords = [...new Set(entries.map(e => e.word))];
        if (uniqueWords.length === 1 && uniqueWords[0] !== word) {
            dictWord.textContent = uniqueWords[0];
        }
        dictEntries.innerHTML = entries.map(entry => `
            <div class="dict-entry">
                ${entry.word !== word ? `<div class="dict-entry-word">${escapeHtml(entry.word)}</div>` : ''}
                <div class="dict-reading">${entry.readings.map(escapeHtml).join('、')}</div>
                <ol class="dict-translations">
                    ${entry.translations.map(t => `<li>${escapeHtml(t)}</li>`).join('')}
                </ol>
            </div>`).join('');
    }

    // ── Rendering ─────────────────────────────────────────────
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
            return `<span class="reader-token" data-surface="${escapeHtml(surface)}" data-base-form="${escapeHtml(baseForm ?? surface)}"${readingAttr}>${inner}</span>`;
        }).join('');
    }

    function showError(message) {
        readerInner.innerHTML = `<p class="error">Erreur : ${message}</p>`;
        resultSection.classList.remove('hidden');
    }

    async function analyzeText(text) {
        uploadBtn.disabled = true;
        uploadBtn.textContent = '⏳ Analyse…';
        resultSection.classList.add('hidden');

        try {
            const uploadRes = await fetch('/api/reader/upload', {
                method: 'POST',
                headers: { 'Content-Type': 'text/plain; charset=utf-8' },
                body: text,
            });
            if (!uploadRes.ok) throw new Error('Upload failed');
            const { id } = await uploadRes.json();

            const analyzeRes = await fetch(`/api/reader/${id}`);
            if (!analyzeRes.ok) throw new Error('Analysis failed');
            const doc = await analyzeRes.json();

            renderDocument(doc);
            resultSection.classList.remove('hidden');
            if (isVertical) resetPagination();
        } catch (err) {
            showError(err.message);
        } finally {
            uploadBtn.disabled = !(fileInput.files[0] || importedText);
            uploadBtn.textContent = 'Analyser';
        }
    }
}

function hasKanji(text) {
    return /[一-鿿㐀-䶿豈-﫿]/.test(text);
}

function escapeHtml(text) {
    return text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
}
