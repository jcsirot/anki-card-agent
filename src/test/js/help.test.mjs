import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { test } from 'node:test';
import { helpModules, getHelpModule } from '../../main/resources/META-INF/resources/help/catalog.js';
import {
    hasSeenTutorial,
    markTutorialSeen,
    canSendCard,
    shouldStartTutorialAutomatically,
    LIBRARY_TUTORIAL_SEEN_KEY,
    TUTORIAL_SEEN_KEY,
} from '../../main/resources/META-INF/resources/help/state.js';
import {
    createDemoCard,
    demoSentence,
    demoTokens,
    demoVocabularyWords,
} from '../../main/resources/META-INF/resources/help/modules/card-agent-demo.js';
import {
    demoDictionaryEntries,
    demoLibraryText,
    demoReaderDocument,
    demoLibraryTextId,
} from '../../main/resources/META-INF/resources/help/modules/library-demo.js';

function memoryStorage() {
    const values = new Map();
    return {
        getItem: key => values.get(key) ?? null,
        setItem: (key, value) => values.set(key, String(value)),
    };
}

test('The Card Agent tutorial starts once per browser and can be replayed manually', () => {
    const storage = memoryStorage();

    assert.equal(shouldStartTutorialAutomatically(storage), true);
    assert.equal(hasSeenTutorial(storage), false);
    markTutorialSeen(storage);
    assert.equal(storage.getItem(TUTORIAL_SEEN_KEY), 'true');
    assert.equal(hasSeenTutorial(storage), true);
    assert.equal(shouldStartTutorialAutomatically(storage), false);
    assert.equal(canSendCard(true), false);
    assert.equal(canSendCard(false), true);
    assert.ok(getHelpModule('card-agent').tutorial.length > 0);
});

test('Card Agent and Library tutorials have independent first-visit state', () => {
    const storage = memoryStorage();

    assert.equal(shouldStartTutorialAutomatically(storage, 'library'), true);
    markTutorialSeen(storage, 'card-agent');
    assert.equal(storage.getItem(TUTORIAL_SEEN_KEY), 'true');
    assert.equal(shouldStartTutorialAutomatically(storage, 'card-agent'), false);
    assert.equal(shouldStartTutorialAutomatically(storage, 'library'), true);
    markTutorialSeen(storage, 'library');
    assert.equal(storage.getItem(LIBRARY_TUTORIAL_SEEN_KEY), 'true');
    assert.equal(shouldStartTutorialAutomatically(storage, 'library'), false);
});

test('Help content is registered as independent, complete feature modules', () => {
    assert.deepEqual(helpModules.map(module => module.id), ['card-agent', 'library']);
    assert.equal(new Set(helpModules.map(module => module.id)).size, helpModules.length);

    for (const module of helpModules) {
        assert.ok(module.title);
        assert.ok(module.summary);
        assert.ok(module.tutorial.length > 0);
        assert.ok(module.guide.length > 0);
        assert.ok(module.tutorial.every(step => step.title && step.description));
        assert.ok(module.guide.every(section => section.title && section.blocks.length > 0));
        assert.ok(module.guide.flatMap(section => section.blocks)
            .filter(block => block.type === 'link')
            .every(link => link.href.startsWith('https://')));
    }
});

test('Tutorial targets refer to controls supplied by the application', async () => {
    const html = await readFile(new URL('../../main/resources/META-INF/resources/anki.html', import.meta.url), 'utf8');
    const reader = await readFile(new URL('../../main/resources/META-INF/resources/reader.js', import.meta.url), 'utf8');
    const app = await readFile(new URL('../../main/resources/META-INF/resources/app.js', import.meta.url), 'utf8');
    const library = await readFile(new URL('../../main/resources/META-INF/resources/library.js', import.meta.url), 'utf8');

    for (const module of helpModules) {
        for (const step of module.tutorial) {
            if (!step.target) continue;
            if (step.target === '#result-content .btn-inline-edit') {
                assert.match(app, /buildInlineEditRow/);
                assert.match(app, /class: 'btn-inline-edit'/);
                continue;
            }
            for (const selector of step.target.split(/\s+/)) {
                if (/^#[\w-]+$/.test(selector)) {
                    assert.match(html, new RegExp(`id="${selector.slice(1)}"`), `${module.id}: ${selector}`);
                } else if (selector.startsWith('[for=')) {
                    assert.match(html, new RegExp(`for="${selector.match(/"([^"]+)"/)[1]}"`), `${module.id}: ${selector}`);
                } else if (selector.startsWith('[data-tab=')) {
                    assert.match(html, new RegExp(`data-tab="${selector.match(/"([^"]+)"/)[1]}"`), `${module.id}: ${selector}`);
                } else if (selector.includes('reader-token')) {
                    assert.match(reader, /class="reader-token"/, `${module.id}: ${selector}`);
                } else if (selector.includes('library-open-btn')) {
                    assert.match(library, /library-open-btn/, `${module.id}: ${selector}`);
                } else {
                    assert.fail(`Unsupported tutorial selector for ${module.id}: ${selector}`);
                }
            }
        }
    }
});

test('The user guide covers Anki setup and the Library reader workflow', () => {
    const cardGuide = getHelpModule('card-agent').guide.flatMap(section => section.blocks)
        .map(block => [block.text, ...(block.items ?? [])].join(' ')).join(' ');
    const libraryGuide = getHelpModule('library').guide.flatMap(section => section.blocks)
        .map(block => [block.text, ...(block.items ?? [])].join(' ')).join(' ');

    assert.match(cardGuide, /AnkiConnect/);
    assert.match(cardGuide, /AnkiConnect Plus/);
    assert.match(cardGuide, /2036732292/);
    assert.match(cardGuide, /webCorsOriginList/);
    assert.match(cardGuide, /Envoyer à Anki/);
    assert.doesNotMatch(cardGuide, /localhost/);
    assert.match(libraryGuide, /\.txt/);
    assert.match(libraryGuide, /furigana/);
    assert.match(libraryGuide, /définition/);
});

test('The Card Agent tutorial provides deterministic local stages and output', () => {
    const cardAgent = getHelpModule('card-agent');
    const card = createDemoCard();
    const analysisStep = cardAgent.tutorial.find(step => step.target === '#grammar-section');
    const resultStep = cardAgent.tutorial.find(step => step.target === '#result-section');

    assert.equal(card.sentence, demoSentence);
    assert.ok(demoTokens.some(token => token.surface === '映画'));
    assert.ok(demoVocabularyWords.includes('映画'));
    assert.equal(card.grammar.definition, "Cette structure est utilisée pour indiquer qu'une action se produit occasionnellement ou parfois, exprimant une habitude non régulière ou une expérience ponctuelle.");
    assert.match(card.grammar.constructionHtml, /class="jp-grammar"/);
    assert.match(card.grammar.constructionHtml, /class="jp-pill">V-る<\/span>/);
    assert.match(card.grammar.constructionHtml, /class="jp-op">\+<\/span>/);
    assert.ok(card.vocabulary.length > 0);
    assert.equal(analysisStep.demoStage, 'analyzed');
    assert.equal(resultStep.demoStage, 'generated');
    assert.match(cardAgent.tutorial.at(-1).description, /ne peut pas être envoyée/);
});

test('Tutorial demo stages bypass live APIs and block sending the sample card', async () => {
    const app = await readFile(new URL('../../main/resources/META-INF/resources/app.js', import.meta.url), 'utf8');
    const help = await readFile(new URL('../../main/resources/META-INF/resources/help/help.js', import.meta.url), 'utf8');

    assert.match(app, /if \(tutorialDemoActive\) \{\s*setTutorialDemoStage\('analyzed'\);\s*return;/);
    assert.match(app, /if \(tutorialDemoActive\) \{\s*setTutorialDemoStage\('generated'\);\s*return;/);
    assert.match(app, /if \(!canSendCard\(tutorialDemoActive\)\) return;/);
    assert.match(app, /sendAnkiBtn\.disabled = !canSendCard\(tutorialDemo\)/);
    assert.match(app, /renderResult\(lastGeneratedCard, \{ tutorialDemo: true \}\)/);
    assert.match(help, /tutorial:demo-stage/);
});

test('Starting either tutorial closes the config page first', async () => {
    const help = await readFile(new URL('../../main/resources/META-INF/resources/help/help.js', import.meta.url), 'utf8');
    const startTutorial = help.slice(
        help.indexOf('function startTutorial(moduleId) {'),
        help.indexOf('\nfunction moveTutorial(', help.indexOf('function startTutorial(moduleId) {'))
    );

    assert.match(startTutorial, /activeModule = module;\s*closeConfigPage\(\);\s*if \(module\.id === 'library'\)/);
});

test('Correction pencils are highlighted together with a reduced-motion fallback', async () => {
    const css = await readFile(new URL('../../main/resources/META-INF/resources/style.css', import.meta.url), 'utf8');
    const cardAgent = getHelpModule('card-agent');
    const correctionStep = cardAgent.tutorial.find(step => step.title === 'Corriger avec les crayons');

    assert.equal(correctionStep.target, '#result-content .btn-inline-edit');
    assert.match(css, /@keyframes help-highlight-pulse/);
    assert.match(css, /@media \(prefers-reduced-motion: reduce\)/);
});

test('The Library tutorial is triggered by first tab activation', async () => {
    const tabs = await readFile(new URL('../../main/resources/META-INF/resources/tabs.js', import.meta.url), 'utf8');
    const help = await readFile(new URL('../../main/resources/META-INF/resources/help/help.js', import.meta.url), 'utf8');

    assert.match(tabs, /new CustomEvent\('app:tab-activated'/);
    assert.match(help, /event\.detail\?\.tabId === 'library'/);
    assert.match(help, /maybeStartLibraryTutorialAutomatically\(\)/);
    assert.match(help, /startInitialTutorial\('library'\)/);
});

test('The Library tutorial simulates importing and reading a local example', () => {
    const libraryModule = getHelpModule('library');
    const dictionaryStep = libraryModule.tutorial.find(step => step.title === 'Consulter un mot');
    const stages = libraryModule.tutorial.map(step => step.demoStage);

    assert.deepEqual(stages, [
        'file-selected',
        'file-selected',
        'file-selected',
        'file-selected',
        'imported',
        'imported',
        'reader',
        'reader',
        'reader',
    ]);
    assert.equal(demoLibraryText.id, demoLibraryTextId);
    assert.equal(demoLibraryText.fileName, 'week-end.txt');
    assert.match(demoLibraryText.content, /図書館/);
    assert.equal(demoLibraryText.content.split('\n\n').length, 3);
    assert.equal(demoReaderDocument.paragraphs.length, 3);
    assert.equal(
        demoReaderDocument.paragraphs
            .map(paragraph => paragraph.sentences.map(sentence => sentence.tokens.map(token => token.surface).join('')).join(''))
            .join('\n\n'),
        demoLibraryText.content
    );
    assert.equal(dictionaryStep.target, '.reader-token[data-base-form="図書館"]');
    assert.equal(dictionaryStep.targetFirstOnly, true);
    assert.match(dictionaryStep.description, /Cliquez sur 図書館/);
    assert.ok(demoReaderDocument.paragraphs[0].sentences[0].tokens.some(token => token.baseForm === '図書館'));
    assert.equal(demoDictionaryEntries('図書館')[0].translations[0], 'bibliothèque');
    assert.deepEqual(demoDictionaryEntries('映画'), []);
    assert.ok(demoReaderDocument.paragraphs
        .flatMap(paragraph => paragraph.sentences)
        .flatMap(sentence => sentence.tokens)
        .filter(token => /[一-鿿㐀-䶿豈-﫿]/.test(token.surface))
        .every(token => !/[ァ-ヺ]/.test(token.reading)));
    assert.match(libraryModule.tutorial[3].description, /aucun document n’est envoyé/);
});

test('The Library tutorial bypasses persistence and server analysis for its sample', async () => {
    const library = await readFile(new URL('../../main/resources/META-INF/resources/library.js', import.meta.url), 'utf8');
    const reader = await readFile(new URL('../../main/resources/META-INF/resources/reader.js', import.meta.url), 'utf8');
    const tabs = await readFile(new URL('../../main/resources/META-INF/resources/tabs.js', import.meta.url), 'utf8');
    const help = await readFile(new URL('../../main/resources/META-INF/resources/help/help.js', import.meta.url), 'utf8');

    assert.match(library, /if \(tutorialDemoActive\) \{\s*setLibraryTutorialDemoStage\('imported'\);\s*return;/);
    assert.match(library, /if \(tutorialDemoActive\) return;\s*\n\s*const requestVersion/);
    assert.match(library, /tutorialDemoDoc: demoReaderDocument/);
    assert.match(reader, /if \(tutorialDemoTab && tutorialDemoDoc\)/);
    assert.match(reader, /if \(tutorialDemoTab\) \{\s*renderDictEntries\(demoDictionaryEntries\(word\), word\);\s*return;/);
    assert.match(tabs, /if \(tab\?\.tutorialDemo\) \{\s*document\.dispatchEvent\(new CustomEvent\('reader:close-tab'/);
    assert.match(help, /tutorial:library-demo-start/);
    assert.match(help, /tutorial:library-demo-stage/);
    assert.match(help, /tutorial:library-demo-stop/);
    assert.match(help, /step\.targetFirstOnly\s*\?\s*\[document\.querySelector\(step\.target\)\]/);
});

test('The help dialog traps keyboard focus while open', async () => {
    const html = await readFile(new URL('../../main/resources/META-INF/resources/anki.html', import.meta.url), 'utf8');
    const help = await readFile(new URL('../../main/resources/META-INF/resources/help/help.js', import.meta.url), 'utf8');

    assert.match(html, /id="help-center"[^>]*role="dialog"[^>]*aria-modal="true"/);
    assert.match(help, /helpCenter\.querySelectorAll\(HELP_FOCUSABLE_SELECTOR\)/);
    assert.match(help, /trapTabKey\(event, focusableElements, document\.activeElement\)/);
});
