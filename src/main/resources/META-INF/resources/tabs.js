import { initReader } from './reader.js';
import { initLibrary, refreshLibrary, refreshMokuroLibrary } from './library.js';
import { initMokuroReader } from './mokuro-reader.js';
import { apiFetch } from './api-client.js';

const cardAgentEl = document.getElementById('tab-card-agent');
const readerEl = document.getElementById('tab-reader');
const mokuroReaderEl = document.getElementById('tab-mokuro-reader');
const libraryEl = document.getElementById('tab-library');
const mangasEl = document.getElementById('tab-mangas');
const dynamicTabsEl = document.getElementById('dynamic-tabs');

const dynamicTabs = new Map();
const activationHistory = [];

let readerInitialized = false;
let mokuroReaderInitialized = false;
let libraryInitialized = false;
let activeTabId = 'card-agent';
let mangasEnabled = false;

export async function loadFeatureTabs() {
    try {
        const response = await apiFetch('/api/features');
        if (!response.ok) {
            throw new Error('Impossible de charger les fonctionnalités.');
        }
        const features = await response.json();
        if (typeof features?.mangasEnabled !== 'boolean') {
            throw new Error('Réponse des fonctionnalités invalide.');
        }
        mangasEnabled = features.mangasEnabled;
        document.querySelector('[data-tab="mangas"]').classList.toggle('hidden', !mangasEnabled);
        if (mangasEnabled && location.hash === '#mangas') {
            switchTab('mangas');
        }
    } catch (error) {
        const errorEl = document.getElementById('feature-error');
        errorEl.textContent = `Erreur : ${error.message}`;
        errorEl.classList.remove('hidden');
    }
    if (!mangasEnabled && location.hash === '#mangas') {
        history.replaceState(history.state, '', '#card-agent');
    }
}

export function switchTab(tabId) {
    const target = isFixedTab(tabId) && (tabId !== 'mangas' || mangasEnabled) ? tabId : 'card-agent';
    setActiveTab(target, { pushHistory: true });
    if (!mangasEnabled && location.hash === '#mangas') {
        history.replaceState(history.state, '', '#card-agent');
    }
}

export function openReaderDynamicTab({
    textId,
    title,
    content,
    text,
    tags,
    tutorialDemo = false,
    tutorialDemoDoc,
}) {
    const textContent = content ?? text;
    const safeTitle = title || 'Sans titre';
    const safeTags = Array.isArray(tags) ? tags : [];
    const tabId = `reader:${textId}`;
    if (!dynamicTabs.has(tabId)) {
        dynamicTabs.set(tabId, {
            id: tabId,
            textId,
            title: safeTitle,
            icon: '📖',
            content: textContent,
            tags: safeTags,
            tutorialDemo,
            tutorialDemoDoc,
        });
        renderDynamicTabs();
    } else {
        const existing = dynamicTabs.get(tabId);
        let shouldRerender = false;
        if (textContent) {
            existing.content = textContent;
        }
        if (title) {
            existing.title = title;
            shouldRerender = true;
        }
        if (tags) {
            existing.tags = safeTags;
            shouldRerender = true;
        }
        existing.tutorialDemo = tutorialDemo;
        existing.tutorialDemoDoc = tutorialDemoDoc;
        if (shouldRerender) {
            renderDynamicTabs();
        }
    }

    setActiveTab(tabId, { pushHistory: true });
}

export function openMokuroDynamicTab(volume) {
    if (!mangasEnabled || !volume?.id) return;

    const tabId = `mokuro:${volume.id}`;
    if (!dynamicTabs.has(tabId)) {
        dynamicTabs.set(tabId, {
            id: tabId,
            volumeId: volume.id,
            title: volume.title || volume.volume || 'Mokuro',
            icon: '🖼️',
            volume,
            kind: 'mokuro',
        });
        renderDynamicTabs();
    } else {
        const existing = dynamicTabs.get(tabId);
        existing.volume = volume;
        existing.title = volume.title || volume.volume || existing.title;
        renderDynamicTabs();
    }

    setActiveTab(tabId, { pushHistory: true });
}

window.__ankiOpenReaderTab = openReaderDynamicTab;
window.__ankiOpenMokuroTab = openMokuroDynamicTab;

function setActiveTab(tabId, { pushHistory }) {
    if (!mangasEnabled && (tabId === 'mangas' || dynamicTabs.get(tabId)?.kind === 'mokuro')) {
        return;
    }
    if (pushHistory) {
        pushInHistory(tabId);
    }
    activeTabId = tabId;

    const isReaderTab = dynamicTabs.has(tabId);
    const isMokuroTab = isReaderTab && dynamicTabs.get(tabId)?.kind === 'mokuro';
    const isLibrary = tabId === 'library';
    const isMangas = tabId === 'mangas';
    const isCardAgent = tabId === 'card-agent';

    cardAgentEl.classList.toggle('hidden', !isCardAgent);
    libraryEl.classList.toggle('hidden', !isLibrary);
    mangasEl.classList.toggle('hidden', !isMangas);
    readerEl.classList.toggle('hidden', !isReaderTab || isMokuroTab);
    mokuroReaderEl.classList.toggle('hidden', !isMokuroTab);

    if (isReaderTab && !isMokuroTab && !readerInitialized) {
        initReader();
        readerInitialized = true;
    }
    if (isMokuroTab && !mokuroReaderInitialized) {
        initMokuroReader();
        mokuroReaderInitialized = true;
    }
    if (isReaderTab && !isMokuroTab) {
        const tab = dynamicTabs.get(tabId);
        if (tab?.content) {
            document.dispatchEvent(new CustomEvent('reader:activate-tab', {
                detail: {
                    tabId: tab.id,
                    text: tab.content,
                    tags: tab.tags || [],
                    title: tab.title,
                    tutorialDemo: tab.tutorialDemo,
                    tutorialDemoDoc: tab.tutorialDemoDoc,
                    sourceLabel: `Bibliothèque · ${tab.title || 'Sans titre'}`,
                },
            }));
        }
    }
    if (isMokuroTab) {
        const tab = dynamicTabs.get(tabId);
        if (tab?.volume) {
            document.dispatchEvent(new CustomEvent('mokuro:activate-tab', {
                detail: {
                    tabId: tab.id,
                    volume: tab.volume,
                },
            }));
        }
    }
    if (isLibrary) {
        if (!libraryInitialized) {
            initLibrary();
            libraryInitialized = true;
        }
        refreshLibrary();
    }
    if (isMangas) {
        if (!libraryInitialized) {
            initLibrary();
            libraryInitialized = true;
        }
        refreshMokuroLibrary();
    }

    updateFixedTabActiveState(tabId);
    updateDynamicTabActiveState(tabId);
    if (isLibrary) {
        document.dispatchEvent(new CustomEvent('app:tab-activated', {
            detail: { tabId },
        }));
    }
}

function renderDynamicTabs() {
    dynamicTabsEl.innerHTML = '';
    for (const tab of dynamicTabs.values()) {
        const tabItem = document.createElement('div');
        tabItem.className = 'dynamic-tab-item';
        tabItem.title = tab.title;

        const tabBtn = document.createElement('button');
        tabBtn.type = 'button';
        tabBtn.className = 'tab-link tab-link--dynamic tab-link--reader';
        tabBtn.dataset.dynamicTabId = tab.id;
        tabBtn.textContent = `${tab.icon} ${truncateTabTitle(tab.title)}`;
        tabBtn.addEventListener('click', () => setActiveTab(tab.id, { pushHistory: true }));

        const closeBtn = document.createElement('button');
        closeBtn.type = 'button';
        closeBtn.className = 'dynamic-tab-close';
        closeBtn.setAttribute('aria-label', `Fermer ${tab.title}`);
        closeBtn.textContent = '×';
        closeBtn.addEventListener('click', e => {
            e.stopPropagation();
            closeDynamicTab(tab.id);
        });

        const tooltip = document.createElement('span');
        tooltip.className = 'dynamic-tab-tooltip';
        tooltip.textContent = tab.title;

        tabItem.append(tabBtn, closeBtn, tooltip);
        dynamicTabsEl.appendChild(tabItem);
    }
    updateDynamicTabActiveState(activeTabId);
}

function closeDynamicTab(tabId) {
    if (!dynamicTabs.has(tabId)) return;
    const tab = dynamicTabs.get(tabId);
    dynamicTabs.delete(tabId);
    removeFromHistory(tabId);
    renderDynamicTabs();
    if (tab?.tutorialDemo) {
        document.dispatchEvent(new CustomEvent('reader:close-tab', {
            detail: { tabId },
        }));
    }
    if (tab?.kind === 'mokuro') {
        document.dispatchEvent(new CustomEvent('mokuro:close-tab', {
            detail: { tabId },
        }));
    }

    if (activeTabId !== tabId) return;
    const fallback = findFallbackTab();
    setActiveTab(fallback, { pushHistory: true });
}

function findFallbackTab() {
    for (let i = activationHistory.length - 1; i >= 0; i--) {
        const tabId = activationHistory[i];
        if (tabId === activeTabId) continue;
        if ((isFixedTab(tabId) && (tabId !== 'mangas' || mangasEnabled)) || dynamicTabs.has(tabId)) {
            return tabId;
        }
    }
    return 'library';
}

function updateFixedTabActiveState(tabId) {
    document.querySelectorAll('.tab-link[data-tab]').forEach(link => {
        link.classList.toggle('tab-link--active', link.dataset.tab === tabId);
    });
}

function updateDynamicTabActiveState(tabId) {
    document.querySelectorAll('.tab-link[data-dynamic-tab-id]').forEach(link => {
        link.classList.toggle('tab-link--active', link.dataset.dynamicTabId === tabId);
    });
}

function pushInHistory(tabId) {
    const previousIndex = activationHistory.lastIndexOf(tabId);
    if (previousIndex !== -1) {
        activationHistory.splice(previousIndex, 1);
    }
    activationHistory.push(tabId);
}

function removeFromHistory(tabId) {
    let index = activationHistory.lastIndexOf(tabId);
    while (index !== -1) {
        activationHistory.splice(index, 1);
        index = activationHistory.lastIndexOf(tabId);
    }
}

function isFixedTab(tabId) {
    return tabId === 'card-agent' || tabId === 'library' || tabId === 'mangas';
}

function activeFixedTabFromHash() {
    if (location.hash === '#library') return 'library';
    if (location.hash === '#mangas') return 'mangas';
    return 'card-agent';
}

function truncateTabTitle(title, maxLength = 20) {
    const text = title || 'Sans titre';
    const chars = Array.from(text);
    if (chars.length <= maxLength) return text;
    return `${chars.slice(0, maxLength - 1).join('')}…`;
}

document.querySelectorAll('.tab-link[data-tab]').forEach(link => {
    link.addEventListener('click', event => {
        event.preventDefault();
        const tabId = link.dataset.tab;
        if (!tabId) return;
        switchTab(tabId);
        history.replaceState(history.state, '', `#${activeTabId}`);
    });
});

document.addEventListener('library:open-reader-text', event => {
    const detail = event.detail || {};
    if (!detail.textId || (!detail.content && !detail.text)) return;
    openReaderDynamicTab(detail);
});

document.addEventListener('tutorial:library-demo-stop', event => {
    const textId = event.detail?.textId;
    if (textId) closeDynamicTab(`reader:${textId}`);
});

document.addEventListener('tutorial:library-demo-stage', event => {
    if (event.detail?.stage === 'reader') return;
    const textId = event.detail?.textId;
    if (textId) closeDynamicTab(`reader:${textId}`);
    switchTab('library');
});

document.addEventListener('library:text-deleted', event => {
    const textId = event.detail?.textId;
    if (!textId) return;
    const tabId = `reader:${textId}`;
    closeDynamicTab(tabId);
});

document.addEventListener('library:mokuro-deleted', event => {
    const volumeId = event.detail?.volumeId;
    if (!volumeId) return;
    closeDynamicTab(`mokuro:${volumeId}`);
});

const initialTab = activeFixedTabFromHash();
if (initialTab === 'mangas') {
    setActiveTab('card-agent', { pushHistory: true });
} else {
    switchTab(initialTab);
}
window.addEventListener('hashchange', () => switchTab(activeFixedTabFromHash()));
