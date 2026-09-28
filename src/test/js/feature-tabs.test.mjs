import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { test } from 'node:test';

const tabsUrl = new URL('../../main/resources/META-INF/resources/tabs.js', import.meta.url);

function element(initialHidden = false) {
    const classes = new Set(initialHidden ? ['hidden'] : []);
    return {
        classList: {
            contains: name => classes.has(name),
            add: (...names) => names.forEach(name => classes.add(name)),
            remove: (...names) => names.forEach(name => classes.delete(name)),
            toggle(name, force) {
                if (force ?? !classes.has(name)) classes.add(name);
                else classes.delete(name);
            },
        },
        dataset: {},
        addEventListener() {},
        setAttribute() {},
        append() {},
        appendChild() {},
        textContent: '',
        innerHTML: '',
    };
}

async function loadTabs(hash, fetchResult) {
    const nodes = new Map();
    const byId = id => {
        if (!nodes.has(id)) nodes.set(id, element(id === 'feature-error'));
        return nodes.get(id);
    };
    const links = ['card-agent', 'library', 'mangas'].map(tab => {
        const link = element(tab === 'mangas');
        link.dataset.tab = tab;
        return link;
    });
    const events = [];
    globalThis.location = { hash };
    globalThis.history = {
        state: { step: 'initial' },
        replaceState(state, title, url) {
            location.hash = url;
        },
    };
    globalThis.document = {
        getElementById: byId,
        querySelector: () => links[2],
        querySelectorAll: selector => selector === '.tab-link[data-tab]' ? links : [],
        createElement: () => element(),
        addEventListener() {},
        dispatchEvent: event => events.push(event),
    };
    globalThis.window = { addEventListener() {} };
    globalThis.CustomEvent = class {
        constructor(type, options) {
            this.type = type;
            this.detail = options.detail;
        }
    };
    globalThis.fetch = async () => fetchResult();
    const tabs = await import(`${tabsUrl.href}?test=${Math.random()}`);
    return { tabs, byId, links, events };
}

test('Mangas is hidden until a successful enabled response; direct entry points stay blocked', async () => {
    const html = await readFile(new URL('../../main/resources/META-INF/resources/anki.html', import.meta.url), 'utf8');
    assert.match(html, /class="tab-link hidden" data-tab="mangas"/);
    const { tabs, byId, links, events } = await loadTabs('#mangas', () => ({
        ok: true,
        json: async () => ({ mangasEnabled: false }),
    }));
    assert.equal(byId('tab-mangas').classList.contains('hidden'), true);
    tabs.switchTab('mangas');
    window.__ankiOpenMokuroTab({ id: 'volume-1' });
    assert.equal(byId('tab-mokuro-reader').classList.contains('hidden'), true);
    assert.equal(links[2].classList.contains('hidden'), true);
    assert.equal(events.length, 0);
    await tabs.loadFeatureTabs();
    assert.equal(location.hash, '#card-agent');
    assert.equal(links[2].classList.contains('hidden'), true);
    assert.equal(byId('tab-card-agent').classList.contains('hidden'), false);
});

test('An enabled response restores the Mangas tab and its Mokuro entry point', async () => {
    const { tabs, byId, links, events } = await loadTabs('#card-agent', () => ({
        ok: true,
        json: async () => ({ mangasEnabled: true }),
    }));
    await tabs.loadFeatureTabs();
    assert.equal(links[2].classList.contains('hidden'), false);
    window.__ankiOpenMokuroTab({ id: 'volume-2', title: 'Volume' });
    assert.equal(byId('tab-mokuro-reader').classList.contains('hidden'), false);
    assert.equal(events.at(-1).type, 'mokuro:activate-tab');
    assert.equal(events.at(-1).detail.tabId, 'mokuro:volume-2');
});

test('A Mangas deep link opens only after the enabled result arrives', async () => {
    const { tabs, byId, links } = await loadTabs('#mangas', () => ({
        ok: true,
        json: async () => ({ mangasEnabled: true }),
    }));
    assert.equal(byId('tab-mangas').classList.contains('hidden'), true);
    await tabs.loadFeatureTabs();
    assert.equal(links[2].classList.contains('hidden'), false);
    assert.equal(byId('tab-mangas').classList.contains('hidden'), false);
});

test('An unavailable feature request shows an error without blocking card UI', async () => {
    const { tabs, byId, links } = await loadTabs('#mangas', () => ({
        ok: false,
        status: 503,
    }));
    await tabs.loadFeatureTabs();
    assert.equal(byId('feature-error').classList.contains('hidden'), false);
    assert.match(byId('feature-error').textContent, /Erreur/);
    assert.equal(byId('tab-card-agent').classList.contains('hidden'), false);
    assert.equal(links[2].classList.contains('hidden'), true);
    assert.equal(location.hash, '#card-agent');
});

test('Activating the Library tab publishes an app tab event', async () => {
    const { tabs, events } = await loadTabs('#card-agent', () => ({
        ok: true,
        json: async () => [],
    }));

    tabs.switchTab('library');

    const activation = events.find(event => event.type === 'app:tab-activated');
    assert.deepEqual(activation?.detail, { tabId: 'library' });
});
