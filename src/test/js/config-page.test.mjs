import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { test } from 'node:test';

const configPageUrl = new URL('../../main/resources/META-INF/resources/config-page.js', import.meta.url);
const htmlUrl = new URL('../../main/resources/META-INF/resources/anki.html', import.meta.url);

function element(initialHidden = false) {
    const classes = new Set(initialHidden ? ['hidden'] : []);
    const listeners = new Map();
    return {
        classList: {
            contains: name => classes.has(name),
            add: (...names) => names.forEach(name => classes.add(name)),
            remove: (...names) => names.forEach(name => classes.delete(name)),
        },
        addEventListener: (name, listener) => listeners.set(name, listener),
        click: () => listeners.get('click')?.(),
        value: '',
        textContent: '',
        disabled: false,
        className: '',
        title: '',
        innerHTML: '',
    };
}

async function openConfigFrom(activePanelId) {
    const nodes = new Map();
    const panelIds = ['tab-card-agent', 'tab-library', 'tab-reader', 'tab-mokuro-reader', 'tab-mangas'];
    const byId = id => {
        if (!nodes.has(id)) {
            nodes.set(id, element(id === 'config-page' || panelIds.includes(id) && id !== activePanelId));
        }
        return nodes.get(id);
    };
    const tabContent = byId('tab-content');
    byId(activePanelId).classList.remove('hidden');
    globalThis.document = {
        getElementById: byId,
    };
    globalThis.fetch = async url => {
        if (url === '/api/user/config') {
            return { ok: true, json: async () => ({ deckName: 'Default' }) };
        }
        if (url === '/api/anki/config') {
            return { ok: true, json: async () => ({ noteType: 'Anki Card' }) };
        }
        throw new Error('AnkiConnect unavailable in test');
    };

    const { initConfigPage, openConfigPage } = await import(`${configPageUrl.href}?test=${Math.random()}`);
    initConfigPage();
    openConfigPage();
    return { byId, tabContent };
}

test('Configuration is outside tab content and restores all tabs when closed', async () => {
    const html = await readFile(htmlUrl, 'utf8');
    const configPagePosition = html.indexOf('id="config-page"');
    const tabContentPosition = html.indexOf('id="tab-content"');
    assert.ok(configPagePosition !== -1 && configPagePosition < tabContentPosition);

    for (const panelId of ['tab-card-agent', 'tab-library', 'tab-reader', 'tab-mokuro-reader', 'tab-mangas']) {
        const { byId, tabContent } = await openConfigFrom(panelId);

        assert.equal(byId('config-page').classList.contains('hidden'), false, `config opens from ${panelId}`);
        assert.equal(tabContent.classList.contains('hidden'), true, 'all tab content is hidden while config is open');
        assert.equal(byId(panelId).classList.contains('hidden'), false, `${panelId} selection is preserved`);

        byId('config-close-btn').click();

        assert.equal(byId('config-page').classList.contains('hidden'), true, 'config closes');
        assert.equal(tabContent.classList.contains('hidden'), false, 'all tab content is restored');
    }
});
