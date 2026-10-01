import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { test } from 'node:test';

const menuUrl = new URL('../../main/resources/META-INF/resources/account-menu.js', import.meta.url);
const htmlUrl = new URL('../../main/resources/META-INF/resources/anki.html', import.meta.url);

function element(initiallyHidden = false) {
    const classes = new Set(initiallyHidden ? ['hidden'] : []);
    const attributes = new Map();
    const listeners = new Map();
    return {
        classList: {
            contains: name => classes.has(name),
            add: (...names) => names.forEach(name => classes.add(name)),
            remove: (...names) => names.forEach(name => classes.delete(name)),
        },
        addEventListener: (name, listener) => listeners.set(name, listener),
        focus() {
            this.focused = true;
        },
        getAttribute: name => attributes.get(name) ?? null,
        setAttribute: (name, value) => attributes.set(name, value),
        listeners,
        focused: false,
    };
}

async function setupMenu() {
    const nodes = new Map([
        ['account-menu', element()],
        ['account-menu-trigger', element()],
        ['account-menu-panel', element(true)],
        ['account-config-action', element()],
        ['account-logout-action', element()],
    ]);
    const documentListeners = new Map();
    nodes.get('account-menu').contains = target => [...nodes.values()].includes(target);
    globalThis.document = {
        getElementById: id => nodes.get(id),
        addEventListener: (name, listener) => documentListeners.set(name, listener),
    };
    const { initAccountMenu } = await import(`${menuUrl.href}?test=${Math.random()}`);
    const configurationOpened = [];
    initAccountMenu(() => configurationOpened.push(true));
    return { nodes, documentListeners, configurationOpened };
}

test('account menu opens, closes from outside, and closes with Escape returning focus', async () => {
    const { nodes, documentListeners } = await setupMenu();
    const trigger = nodes.get('account-menu-trigger');
    const panel = nodes.get('account-menu-panel');

    trigger.listeners.get('click')();
    assert.equal(trigger.getAttribute('aria-expanded'), 'true');
    assert.equal(panel.classList.contains('hidden'), false);

    documentListeners.get('click')({ target: {} });
    assert.equal(trigger.getAttribute('aria-expanded'), 'false');
    assert.equal(panel.classList.contains('hidden'), true);

    trigger.listeners.get('click')();
    documentListeners.get('keydown')({ key: 'Escape' });
    assert.equal(trigger.getAttribute('aria-expanded'), 'false');
    assert.equal(trigger.focused, true);
});

test('configuration selection opens the existing page and closes the menu', async () => {
    const { nodes, configurationOpened } = await setupMenu();
    const trigger = nodes.get('account-menu-trigger');
    const panel = nodes.get('account-menu-panel');
    trigger.listeners.get('click')();

    nodes.get('account-config-action').listeners.get('click')();

    assert.deepEqual(configurationOpened, [true]);
    assert.equal(trigger.getAttribute('aria-expanded'), 'false');
    assert.equal(panel.classList.contains('hidden'), true);
});

test('logout remains a link and closes the menu when selected', async () => {
    const html = await readFile(htmlUrl, 'utf8');
    assert.match(html, /id="account-logout-action"[^>]*href="\/logout"/);

    const { nodes } = await setupMenu();
    const trigger = nodes.get('account-menu-trigger');
    trigger.listeners.get('click')();
    nodes.get('account-logout-action').listeners.get('click')();

    assert.equal(trigger.getAttribute('aria-expanded'), 'false');
});
