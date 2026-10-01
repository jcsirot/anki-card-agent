import { initAnki, sendToAnki, checkModelExists, createAnkiModel, ankiTemplatesUpToDate, updateAnkiTemplates } from './anki.js';
import { initConfigPage, openConfigPage } from './config-page.js';
import { initAccountMenu } from './account-menu.js';
import { buildImageSection, clearAttachedImage, getAttachedImage } from './card-image.js';
import { checkAuth } from './auth.js';
import { apiFetch } from './api-client.js';
import { loadFeatureTabs } from './tabs.js';
import { initHelp } from './help/help.js';
import {
  createDemoCard,
  demoSentence,
  demoTokens,
  demoVocabularyWords,
} from './help/modules/card-agent-demo.js';
import { canSendCard } from './help/state.js';

// ── Anki model check (at login) ───────────────────────────────
async function checkAnkiModel() {
  let noteType;
  try {
    const res = await apiFetch('/api/anki/config');
    ({ noteType } = res.ok ? await res.json() : {});
    if (!noteType) return;
    const exists = await checkModelExists(noteType);
    if (exists) {
      // Model exists — check if templates are up to date
      checkAnkiTemplates(noteType);
      return;
    }
  } catch {
    // Anki not reachable — skip silently, user will notice when sending a card
    return;
  }

  // Note type missing: show modal
  const modal = document.getElementById('anki-model-modal');
  document.getElementById('anki-model-name').textContent = noteType;
  modal.classList.remove('hidden');

  document.getElementById('anki-model-later-btn').addEventListener('click', () => {
    modal.classList.add('hidden');
  });

  document.getElementById('anki-model-create-btn').addEventListener('click', async () => {
    const createBtn = document.getElementById('anki-model-create-btn');
    const errBox    = document.getElementById('anki-model-modal-error');
    createBtn.disabled = true;
    createBtn.textContent = '⏳ Création…';
    errBox.classList.add('hidden');
    try {
      await createAnkiModel();
      modal.classList.add('hidden');
      // Newly created model has up-to-date templates — no need to check
    } catch (err) {
      errBox.textContent = `Erreur : ${err.message}`;
      errBox.classList.remove('hidden');
      createBtn.disabled = false;
      createBtn.textContent = 'Créer le type de note';
    }
  });
}

// ── Anki templates check (at login, only if model exists) ────
async function checkAnkiTemplates(noteType) {
  try {
    const upToDate = await ankiTemplatesUpToDate(noteType);
    if (upToDate) return;
  } catch {
    return;
  }

  const modal = document.getElementById('anki-templates-modal');
  document.getElementById('anki-templates-model-name').textContent = noteType;
  modal.classList.remove('hidden');

  document.getElementById('anki-templates-later-btn').addEventListener('click', () => {
    modal.classList.add('hidden');
  });

  document.getElementById('anki-templates-update-btn').addEventListener('click', async () => {
    const updateBtn = document.getElementById('anki-templates-update-btn');
    const errBox    = document.getElementById('anki-templates-modal-error');
    updateBtn.disabled = true;
    updateBtn.textContent = '⏳ Mise à jour…';
    errBox.classList.add('hidden');
    try {
      await updateAnkiTemplates();
      modal.classList.add('hidden');
    } catch (err) {
      errBox.textContent = `Erreur : ${err.message}`;
      errBox.classList.remove('hidden');
      updateBtn.disabled = false;
      updateBtn.textContent = 'Mettre à jour';
    }
  });
}

checkAuth().then(async email => {
  if (!email) return;
  await loadFeatureTabs();
  await initAnki();
  await initHelp();
  checkAnkiModel();
  restoreFromHistory();
});
initConfigPage();
initAccountMenu(openConfigPage);

// ── History API ────────────────────────────────────────────────
// Set initial state on fresh navigation (not after back/forward).
if (!history.state) history.replaceState({ step: 'initial' }, '');

// ── Build version ─────────────────────────────────────────────
fetch('/api/build-info')
  .then(r => r.ok ? r.json() : null)
  .then(data => {
    if (data?.commit) {
      document.getElementById('build-version').textContent = data.commit;
    }
  })
  .catch(() => {});

const sentenceInput   = document.getElementById('sentence');
const analyzeBtn      = document.getElementById('analyze-btn');
const resetBtn        = document.getElementById('reset-btn');
const sentenceDisplay = document.getElementById('sentence-display');
const grammarSection  = document.getElementById('grammar-section');
const grammarInput    = document.getElementById('grammar-point');
const noGrammarCheck  = document.getElementById('no-grammar-check');

noGrammarCheck.addEventListener('change', () => {
  grammarInput.disabled = noGrammarCheck.checked;
  if (noGrammarCheck.checked) grammarInput.value = '';
  updateAnalyzedState();
});
const vocabSection    = document.getElementById('vocab-section');
const vocabList       = document.getElementById('vocab-list');
const vocabInput      = document.getElementById('vocab-input');
const vocabAddBtn     = document.getElementById('vocab-add-btn');
const generateBtn     = document.getElementById('generate-btn');
const resultSection   = document.getElementById('result-section');
const resultContent   = document.getElementById('result-content');
const sendAnkiBtn     = document.getElementById('send-anki-btn');
const newCardBtn      = document.getElementById('new-card-btn');

let lastGeneratedCard = null;
let lastTokens = null;
let lastFuriganaHtml = null;
let tutorialDemoActive = false;
let tutorialDemoStage = null;
let tutorialDemoSnapshot = null;

document.addEventListener('tutorial:demo-start', beginTutorialDemo);
document.addEventListener('tutorial:demo-stage', event => {
  setTutorialDemoStage(event.detail?.stage);
});
document.addEventListener('tutorial:demo-stop', endTutorialDemo);

// ── Vocab state ──────────────────────────────────────────────
const vocabWords = new Set();

function addVocabWord(word) {
  word = word.trim();
  if (!word || vocabWords.has(word)) return;
  vocabWords.add(word);
  renderVocabList();
  updateAnalyzedState();
}

function removeVocabWord(word) {
  vocabWords.delete(word);
  renderVocabList();
  updateAnalyzedState();
}

function renderVocabList() {
  vocabList.innerHTML = '';
  vocabWords.forEach(word => {
    const li = document.createElement('li');
    li.className = 'vocab-item';

    const span = document.createElement('span');
    span.textContent = word;

    const btn = document.createElement('button');
    btn.className = 'btn-icon btn-icon--remove';
    btn.title = 'Supprimer';
    btn.textContent = '×';
    btn.addEventListener('click', () => removeVocabWord(word));

    li.appendChild(span);
    li.appendChild(btn);
    vocabList.appendChild(li);
  });
}

vocabAddBtn.addEventListener('click', () => {
  addVocabWord(vocabInput.value);
  vocabInput.value = '';
  vocabInput.focus();
});

vocabInput.addEventListener('keydown', e => {
  if (e.key === 'Enter') vocabAddBtn.click();
});

// ── Sentence input ───────────────────────────────────────────
sentenceInput.addEventListener('input', () => {
  analyzeBtn.disabled = sentenceInput.value.trim() === '';
});

analyzeBtn.addEventListener('click', async () => {
  if (tutorialDemoActive) {
    setTutorialDemoStage('analyzed');
    return;
  }

  const sentence = sentenceInput.value.trim();
  if (!sentence) return;

  setLoading(true);

  try {
    const response = await apiFetch('/api/analyze', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ sentence }),
    });

    if (!response.ok) throw new Error(`HTTP ${response.status}`);

    const tokens = await response.json();
    lastTokens = tokens;
    showTokenDisplay(tokens);
    history.pushState({ step: 'analyzed', sentence, tokens }, '');
  } catch (err) {
    sentenceDisplay.innerHTML = `<p class="error">Erreur : ${err.message}</p>`;
    sentenceDisplay.classList.remove('hidden');
    sentenceInput.classList.add('hidden');
  } finally {
    setLoading(false);
  }
});

// The attached image is dropped on the two explicit resets only, never in
// restoreInitialView(): that one doubles as a helper when replaying a history
// entry, where the image must survive.
function resetAll() {
  if (tutorialDemoActive) {
    setTutorialDemoStage('sentence');
    return;
  }

  restoreInitialView('');
  clearAttachedImage();
  history.pushState({ step: 'initial' }, '');
}

// "Modifier" preserves the sentence for editing; "Nouvelle carte" clears everything.
resetBtn.addEventListener('click', () => {
  if (tutorialDemoActive) {
    setTutorialDemoStage('sentence');
    return;
  }

  const sentence = sentenceInput.value.trim() || sentenceDisplay.textContent.trim();
  restoreInitialView(sentence);
  clearAttachedImage();
  history.pushState({ step: 'initial', sentence }, '');
});
newCardBtn.addEventListener('click', resetAll);

function setLoading(loading) {
  analyzeBtn.disabled = loading;
  analyzeBtn.textContent = loading ? 'Analyse…' : 'Analyser';
}

function showTokenDisplay(tokens) {
  sentenceDisplay.innerHTML = '';

  tokens.forEach(token => {
    // Render newline tokens as actual line breaks
    if (token.surface === '\n' || token.surface === '\r\n') {
      sentenceDisplay.appendChild(document.createElement('br'));
      return;
    }

    const span = document.createElement('span');
    span.className = 'token' + (token.partOfSpeech === '記号' ? ' token--punct' : '');
    span.textContent = token.surface;
    span.dataset.pos = token.partOfSpeech ?? '';

    if (token.reading && token.reading !== token.surface) {
      span.dataset.reading = token.reading;
    }
    if (token.baseForm) {
      span.dataset.baseForm = token.baseForm;
    }

    // Double-click adds the base form (or surface if no base form) to vocab
    if (token.partOfSpeech !== '記号') {
      span.addEventListener('dblclick', () => {
        const word = span.dataset.baseForm || token.surface;
        addVocabWord(word);
        // Brief visual feedback
        span.classList.add('token--added');
        setTimeout(() => span.classList.remove('token--added'), 600);
      });
    }

    sentenceDisplay.appendChild(span);
  });

  sentenceInput.classList.add('hidden');
  sentenceDisplay.classList.remove('hidden');
  analyzeBtn.classList.add('hidden');
  resetBtn.classList.remove('hidden');
  grammarSection.classList.remove('hidden');
  vocabSection.classList.remove('hidden');
  document.getElementById('grammar-point').focus();
}


// ── Generate Card ────────────────────────────────────────────
generateBtn.addEventListener('click', async () => {
  if (tutorialDemoActive) {
    setTutorialDemoStage('generated');
    return;
  }

  const sentence        = sentenceInput.value.trim() || sentenceDisplay.textContent.trim();
  const noGrammar       = noGrammarCheck.checked;
  const grammarPoint    = noGrammar ? null : document.getElementById('grammar-point').value.trim();
  const vocabularyWords = [...vocabWords];

  // Snapshot the analyzed form state before navigating forward
  history.replaceState({
    step: 'analyzed', sentence, tokens: lastTokens,
    grammarPoint, noGrammar, vocabWords: vocabularyWords,
  }, '');

  generateBtn.disabled = true;
  generateBtn.classList.add('btn-generate--loading');
  generateBtn.querySelector('.btn-label').textContent = 'Génération…';
  resultSection.classList.add('hidden');
  lastGeneratedCard = null;

  try {
    const response = await apiFetch('/api/cards', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ sentence, grammarPoint, vocabularyWords }),
    });

    if (!response.ok) throw new Error(`HTTP ${response.status}`);

    lastGeneratedCard = await response.json();
    renderResult(lastGeneratedCard);
    history.pushState({
      step: 'result', sentence, tokens: lastTokens,
      grammarPoint, noGrammar, vocabWords: vocabularyWords,
      card: lastGeneratedCard,
    }, '');
  } catch (err) {
    resultContent.innerHTML = `<p class="error">Erreur : ${err.message}</p>`;
    resultSection.classList.remove('hidden');
  } finally {
    generateBtn.disabled = false;
    generateBtn.classList.remove('btn-generate--loading');
    generateBtn.querySelector('.btn-label').textContent = '✦ Generate Card';
  }
});

sendAnkiBtn.addEventListener('click', async () => {
  if (!canSendCard(tutorialDemoActive)) return;
  if (!lastGeneratedCard) return;

  sendAnkiBtn.disabled = true;
  sendAnkiBtn.textContent = '⏳ Envoi…';

  // Clear previous errors
  resultSection.querySelectorAll('.error').forEach(el => el.remove());

  try {
    const noteId = await sendToAnki(lastGeneratedCard, getAttachedImage());
    sendAnkiBtn.textContent = `✓ Ajouté (#${noteId})`;
    sendAnkiBtn.classList.add('btn-generate--success');
    newCardBtn.classList.remove('hidden');
  } catch (err) {
    sendAnkiBtn.disabled = false;
    sendAnkiBtn.textContent = '🗂 Envoyer à Anki';
    sendAnkiBtn.title = '';
    const errEl = document.createElement('p');
    errEl.className = 'error';
    errEl.textContent = `Erreur Anki : ${err.message}`;
    resultSection.querySelector('.btn-row').prepend(errEl);
  }
});

async function renderResult(card, { tutorialDemo = false, furiganaHtml = null, skipFuriganaRequest = false } = {}) {
  resultContent.innerHTML = '';
  if (!tutorialDemo && !furiganaHtml) lastFuriganaHtml = null;

  const sentenceEl = createEl('div', { class: 'result-sentence' });
  sentenceEl.textContent = card.sentence;
  resultContent.appendChild(sentenceEl);
  if (tutorialDemo) {
    resultContent.appendChild(createEl('p', { class: 'tutorial-demo-output-note' }, 'Résultat d’exemple fixe : aucun appel à l’IA n’a été effectué.'));
  } else if (furiganaHtml) {
    lastFuriganaHtml = furiganaHtml;
    sentenceEl.innerHTML = furiganaHtml;
  } else if (!skipFuriganaRequest) {
    apiFetch('/api/analyze/furigana?type=ruby', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ sentence: card.sentence }),
    })
      .then(r => r.ok ? r.text() : null)
      .then(html => {
        if (!html) return;
        lastFuriganaHtml = html;
        sentenceEl.innerHTML = html;
      })
      .catch(() => {}); // keep plain text on error
  }

  // Translation row
  resultContent.appendChild(buildInlineEditRow({
    label:     'Traduction',
    getValue:  () => lastGeneratedCard.translation,
    setValue:  v  => { lastGeneratedCard.translation = v; },
    inputClass: 'result-translation-input',
    displayClass: 'result-translation',
    multiline: true,
  }));

  // Image section (optional) — placed like in the Anki back template:
  // sentence, translation, image, grammar, vocabulary
  if (tutorialDemo) {
    resultContent.appendChild(createEl('p', { class: 'tutorial-demo-output-note' }, 'L’ajout d’image est disponible hors du tutoriel.'));
  } else {
    resultContent.appendChild(buildImageSection());
  }

  // Grammar section
  if (card.grammar) {
    resultContent.appendChild(buildGrammarSection(card.grammar));
  }

  // Vocabulary section
  if (card.vocabulary?.length) {
    resultContent.appendChild(buildVocabSection(card.vocabulary));
  }

  sendAnkiBtn.disabled = !canSendCard(tutorialDemo);
  sendAnkiBtn.textContent = tutorialDemo ? '🗂 Envoi désactivé en mode tutoriel' : '🗂 Envoyer à Anki';
  sendAnkiBtn.title = tutorialDemo ? 'La carte d’exemple n’est pas envoyée à Anki.' : '';
  sendAnkiBtn.classList.remove('btn-generate--success');
  resultSection.classList.remove('hidden');
  resultSection.scrollIntoView({ behavior: 'smooth', block: 'start' });
}

// ── Generic single-field inline edit row ─────────────────────
function buildInlineEditRow({ label, getValue, setValue, inputClass = 'result-edit-input', displayClass = '', multiline = false }) {
  const row = createEl('div', { class: 'result-inline-row' });
  row.appendChild(createEl('span', { class: 'result-label' }, label));

  const display = createEl('span', { class: displayClass });
  display.textContent = getValue();

  const editBtn = createEl('button', { class: 'btn-inline-edit', title: 'Modifier' }, '✏️');

  const activate = () => {
    const input = multiline
      ? createEl('textarea', { class: inputClass, rows: '3' })
      : createEl('input', { type: 'text', class: inputClass });
    input.value = getValue();
    const confirmBtn = createEl('button', { class: 'btn-inline-confirm' }, '✓');
    const cancelBtn  = createEl('button', { class: 'btn-inline-cancel', title: 'Annuler' }, '✕');

    const confirm = () => {
      const val = input.value.trim() || input.value;
      setValue(val);
      display.textContent = val;
      restore();
      updateResultState();
    };
    const cancel = () => restore();

    const restore = () => {
      input.replaceWith(display);
      confirmBtn.remove();
      cancelBtn.replaceWith(editBtn);
    };

    confirmBtn.addEventListener('click', confirm);
    cancelBtn.addEventListener('click', cancel);
    input.addEventListener('keydown', e => {
      if (!multiline && e.key === 'Enter') confirm();
      if (e.key === 'Escape') cancel();
    });

    display.replaceWith(input);
    editBtn.replaceWith(cancelBtn);
    row.insertBefore(confirmBtn, cancelBtn);
    input.focus();
    if (!multiline) input.select();
  };

  editBtn.addEventListener('click', activate);
  row.append(display, editBtn);
  return row;
}

// ── Grammar section ───────────────────────────────────────────
function buildGrammarSection(grammar) {
  const section = createEl('div', { class: 'result-section' });

  const header = createEl('div', { class: 'result-section-header' });
  header.appendChild(createEl('span', { class: 'result-label' }, 'Grammaire'));
  const editBtn = createEl('button', { class: 'btn-inline-edit', title: 'Modifier la grammaire' }, '✏️');
  header.appendChild(editBtn);
  section.appendChild(header);

  const body = createEl('div', { class: 'grammar-body' });
  renderGrammarBody(body, grammar);
  section.appendChild(body);

  editBtn.addEventListener('click', () => {
    editBtn.style.display = 'none';
    body.innerHTML = '';

    const titleInput = Object.assign(createEl('input', { type: 'text', class: 'result-edit-input', placeholder: 'Titre' }), { value: grammar.title });
    const defInput   = Object.assign(createEl('input', { type: 'text', class: 'result-edit-input', placeholder: 'Définition' }), { value: grammar.definition });

    // Split view: textarea (code) + live preview
    const splitView  = createEl('div', { class: 'grammar-html-editor' });
    const codePane   = createEl('div', { class: 'grammar-html-editor__code' });
    const previewPane = createEl('div', { class: 'grammar-html-editor__preview' });
    const codeLabel  = createEl('span', { class: 'grammar-html-editor__label' }, 'HTML');
    const prevLabel  = createEl('span', { class: 'grammar-html-editor__label' }, 'Aperçu');
    const constInput = Object.assign(
      createEl('textarea', { class: 'grammar-html-editor__textarea', spellcheck: 'false' }),
      { value: grammar.constructionHtml ?? grammar.construction ?? '' }
    );
    const previewContent = createEl('div', { class: 'grammar-html-editor__preview-content' });

    const updatePreview = () => { previewContent.innerHTML = constInput.value; };
    constInput.addEventListener('input', updatePreview);
    updatePreview();

    codePane.append(codeLabel, constInput);
    previewPane.append(prevLabel, previewContent);
    splitView.append(codePane, previewPane);

    const btnRow     = createEl('div', { class: 'edit-btn-row' });
    const confirmBtn = createEl('button', { class: 'btn-inline-confirm' }, '✓ Valider');
    const cancelBtn  = createEl('button', { class: 'btn-inline-cancel' }, '✕ Annuler');
    btnRow.append(confirmBtn, cancelBtn);

    const confirm = () => {
      grammar.title            = titleInput.value.trim() || grammar.title;
      grammar.definition       = defInput.value.trim()   || grammar.definition;
      grammar.constructionHtml = constInput.value.trim() || null;
      renderGrammarBody(body, grammar);
      editBtn.style.display = '';
      updateResultState();
    };
    const cancel = () => {
      renderGrammarBody(body, grammar);
      editBtn.style.display = '';
    };

    confirmBtn.addEventListener('click', confirm);
    cancelBtn.addEventListener('click', cancel);
    [titleInput, defInput].forEach(el =>
      el.addEventListener('keydown', e => {
        if (e.key === 'Enter')  confirm();
        if (e.key === 'Escape') cancel();
      })
    );
    constInput.addEventListener('keydown', e => {
      if (e.key === 'Escape') cancel();
    });

    body.append(titleInput, defInput, splitView, btnRow);
    titleInput.focus();
  });

  return section;
}

function renderGrammarBody(body, grammar) {
  body.innerHTML = '';
  const strong = createEl('strong', {}, grammar.title);
  const sep    = document.createTextNode(` — ${grammar.definition}`);
  const constr = createEl('div', { class: 'result-construction' });

  if (grammar.constructionHtml) {
    constr.innerHTML = grammar.constructionHtml;
  } else {
    constr.textContent = grammar.construction;
  }

  body.append(strong, sep, constr);
}

// ── Vocabulary section ────────────────────────────────────────
function buildVocabSection(vocabulary) {
  const section = createEl('div', { class: 'result-section' });
  section.appendChild(createEl('span', { class: 'result-label' }, 'Vocabulaire'));

  const ul = createEl('ul', { class: 'result-vocab' });
  vocabulary.forEach((v, i) => ul.appendChild(buildVocabItem(v, i)));
  section.appendChild(ul);
  return section;
}

function buildVocabItem(v, index) {
  const li = createEl('li', { class: 'result-vocab-item' });
  renderVocabItemView(li, v, index);
  return li;
}

function renderVocabItemView(li, v, index) {
  li.innerHTML = '';

  const display = createEl('span', { class: 'vocab-item-display' });
  const strong  = createEl('strong', {}, v.dictionaryForm);
  display.appendChild(strong);
  if (v.reading) {
    display.appendChild(document.createTextNode(' '));
    display.appendChild(createEl('span', { class: 'result-reading' }, v.reading));
  }
  display.appendChild(document.createTextNode(' '));
  display.appendChild(createEl('span', { class: 'result-pos' }, v.partOfSpeech ?? ''));
  display.appendChild(document.createTextNode(` — ${v.definition}`));

  const editBtn = createEl('button', { class: 'btn-inline-edit', title: 'Modifier' }, '✏️');
  editBtn.addEventListener('click', () => enterVocabItemEdit(li, v, index));

  const deleteBtn = createEl('button', { class: 'btn-inline-delete', title: 'Supprimer' }, '×');
  deleteBtn.addEventListener('click', () => {
    lastGeneratedCard.vocabulary.splice(index, 1);
    li.remove();
    updateResultState();
  });

  li.append(display, editBtn, deleteBtn);
}

function enterVocabItemEdit(li, v, index) {
  // Snapshot original values for cancel
  const orig = { dictionaryForm: v.dictionaryForm, reading: v.reading, definition: v.definition };

  li.innerHTML = '';

  const dictInput  = Object.assign(createEl('input', { type: 'text', class: 'result-edit-input result-edit-input--sm', placeholder: 'Forme dict.' }), { value: v.dictionaryForm });
  const readInput  = Object.assign(createEl('input', { type: 'text', class: 'result-edit-input result-edit-input--sm', placeholder: 'Lecture' }),     { value: v.reading ?? '' });
  const defInput   = Object.assign(createEl('input', { type: 'text', class: 'result-edit-input', placeholder: 'Définition' }),                        { value: v.definition });
  const confirmBtn = createEl('button', { class: 'btn-inline-confirm' }, '✓');
  const cancelBtn  = createEl('button', { class: 'btn-inline-cancel',  title: 'Annuler' }, '✕');

  const confirm = () => {
    v.dictionaryForm = dictInput.value.trim() || v.dictionaryForm;
    v.reading        = readInput.value.trim();
    v.definition     = defInput.value.trim()  || v.definition;
    lastGeneratedCard.vocabulary[index] = v;
    renderVocabItemView(li, v, index);
    updateResultState();
  };
  const cancel = () => {
    Object.assign(v, orig);
    renderVocabItemView(li, v, index);
  };

  confirmBtn.addEventListener('click', confirm);
  cancelBtn.addEventListener('click', cancel);
  [dictInput, readInput, defInput].forEach(el =>
    el.addEventListener('keydown', e => {
      if (e.key === 'Enter')  confirm();
      if (e.key === 'Escape') cancel();
    })
  );

  li.append(dictInput, readInput, defInput, confirmBtn, cancelBtn);
  dictInput.focus();
}

function escapeHtml(str) {
  return str.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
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

// ── Grammar input change → keep analyzed history entry in sync ─
grammarInput.addEventListener('input', updateAnalyzedState);

// ── History helpers ───────────────────────────────────────────

/** Reset all DOM to the blank initial state without touching history. */
function restoreInitialView(sentence = '') {
  sentenceDisplay.classList.add('hidden');
  sentenceDisplay.innerHTML = '';
  sentenceInput.value = sentence;
  sentenceInput.classList.remove('hidden');
  sentenceInput.focus();
  resetBtn.classList.add('hidden');
  analyzeBtn.classList.remove('hidden');
  analyzeBtn.disabled = sentence === '';
  grammarSection.classList.add('hidden');
  grammarInput.value = '';
  noGrammarCheck.checked = false;
  grammarInput.disabled = false;
  vocabSection.classList.add('hidden');
  vocabWords.clear();
  renderVocabList();
  resultSection.classList.add('hidden');
  resultContent.innerHTML = '';
  sendAnkiBtn.textContent = '🗂 Envoyer à Anki';
  sendAnkiBtn.title = '';
  sendAnkiBtn.disabled = false;
  sendAnkiBtn.classList.remove('btn-generate--success');
  newCardBtn.classList.add('hidden');
  lastGeneratedCard = null;
  lastTokens = null;
  lastFuriganaHtml = null;
}

/** Restore the analyzed step (tokens shown, grammar/vocab form). */
function restoreAnalyzedView(state) {
  restoreInitialView();
  sentenceInput.value = state.sentence;
  lastTokens = state.tokens;
  showTokenDisplay(state.tokens);
  if (state.noGrammar) {
    noGrammarCheck.checked = true;
    grammarInput.disabled = true;
  } else {
    grammarInput.value = state.grammarPoint ?? '';
  }
  (state.vocabWords ?? []).forEach(w => vocabWords.add(w));
  renderVocabList();
}

/** Restore the result step (analyzed view + card rendered). */
async function restoreResultView(state, options) {
  restoreAnalyzedView(state);
  lastGeneratedCard = state.card;
  await renderResult(state.card, options);
}

/** Replace the current analyzed history entry with up-to-date form values. */
function updateAnalyzedState() {
  if (tutorialDemoActive) return;
  if (history.state?.step !== 'analyzed') return;
  const sentence = sentenceInput.value.trim() || sentenceDisplay.textContent.trim();
  history.replaceState({
    step: 'analyzed',
    sentence,
    tokens: lastTokens,
    grammarPoint: noGrammarCheck.checked ? null : grammarInput.value.trim(),
    noGrammar: noGrammarCheck.checked,
    vocabWords: [...vocabWords],
  }, '');
}

/** Replace the current result history entry with the latest card state. */
function updateResultState() {
  if (tutorialDemoActive) return;
  if (history.state?.step !== 'result') return;
  history.replaceState({ ...history.state, card: lastGeneratedCard }, '');
}

/** Restore UI from an existing history.state on page load (e.g. after refresh). */
function restoreFromHistory() {
  const s = history.state;
  if (!s || s.step === 'initial') return;
  if (s.step === 'analyzed') restoreAnalyzedView(s);
  if (s.step === 'result')   restoreResultView(s);
}

function beginTutorialDemo() {
  if (tutorialDemoActive) return;

  const currentView = !resultSection.classList.contains('hidden')
    ? 'result'
    : !grammarSection.classList.contains('hidden')
      ? 'analyzed'
      : 'initial';
  tutorialDemoSnapshot = {
    view: currentView,
    sentence: sentenceInput.value || sentenceDisplay.textContent.trim(),
    tokens: lastTokens ? lastTokens.map(token => ({ ...token })) : null,
    grammarPoint: grammarInput.value,
    noGrammar: noGrammarCheck.checked,
    vocabWords: [...vocabWords],
    card: lastGeneratedCard ? structuredClone(lastGeneratedCard) : null,
    historyState: history.state,
    furiganaHtml: lastFuriganaHtml,
    sendText: sendAnkiBtn.textContent,
    sendTitle: sendAnkiBtn.title,
    sendDisabled: sendAnkiBtn.disabled,
    sendSuccess: sendAnkiBtn.classList.contains('btn-generate--success'),
    newCardHidden: newCardBtn.classList.contains('hidden'),
  };

  tutorialDemoActive = true;
  document.getElementById('tutorial-demo-banner').classList.remove('hidden');
  setTutorialDemoStage('sentence');
}

function setTutorialDemoStage(stage) {
  if (!tutorialDemoActive || !['sentence', 'analyzed', 'generated'].includes(stage) || stage === tutorialDemoStage) {
    return;
  }
  if (stage === 'generated' && tutorialDemoStage !== 'analyzed') {
    setTutorialDemoStage('analyzed');
  }

  if (stage === 'sentence') {
    restoreInitialView(demoSentence);
  } else if (stage === 'analyzed') {
    restoreInitialView(demoSentence);
    lastTokens = demoTokens.map(token => ({ ...token }));
    showTokenDisplay(lastTokens);
    grammarInput.value = '〜ことがある';
    noGrammarCheck.checked = false;
    grammarInput.disabled = false;
    demoVocabularyWords.forEach(word => vocabWords.add(word));
    renderVocabList();
  } else {
    lastGeneratedCard = createDemoCard();
    renderResult(lastGeneratedCard, { tutorialDemo: true });
  }

  tutorialDemoStage = stage;
}

function endTutorialDemo() {
  if (!tutorialDemoActive || !tutorialDemoSnapshot) return;

  const snapshot = tutorialDemoSnapshot;
  tutorialDemoActive = false;
  tutorialDemoStage = null;
  tutorialDemoSnapshot = null;
  document.getElementById('tutorial-demo-banner').classList.add('hidden');

  if (snapshot.view === 'result' && snapshot.card) {
    restoreAnalyzedView(snapshot);
    lastGeneratedCard = snapshot.card;
    renderResult(snapshot.card, {
      furiganaHtml: snapshot.furiganaHtml,
      skipFuriganaRequest: true,
    });
    sendAnkiBtn.textContent = snapshot.sendText;
    sendAnkiBtn.title = snapshot.sendTitle;
    sendAnkiBtn.disabled = snapshot.sendDisabled;
    sendAnkiBtn.classList.toggle('btn-generate--success', snapshot.sendSuccess);
    newCardBtn.classList.toggle('hidden', snapshot.newCardHidden);
  } else if (snapshot.view === 'analyzed' && snapshot.tokens) {
    restoreAnalyzedView(snapshot);
  } else {
    restoreInitialView(snapshot.sentence);
  }
  history.replaceState(snapshot.historyState, '');
}

// ── Popstate ──────────────────────────────────────────────────
window.addEventListener('popstate', e => {
  const s = e.state;
  if (!s) return;
  if (s.step === 'initial')  restoreInitialView(s.sentence ?? '');
  if (s.step === 'analyzed') restoreAnalyzedView(s);
  if (s.step === 'result')   restoreResultView(s);
});
