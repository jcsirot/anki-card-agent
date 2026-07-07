import { initReader } from './reader.js';
import { initLibrary, refreshLibrary } from './library.js';

const cardAgentEl = document.getElementById('tab-card-agent');
const readerEl = document.getElementById('tab-reader');
const libraryEl = document.getElementById('tab-library');
const dynamicTabsEl = document.getElementById('dynamic-tabs');

const dynamicTabs = new Map();
const activationHistory = [];

let readerInitialized = false;
let libraryInitialized = false;
let activeTabId = 'card-agent';

export function switchTab(tabId) {
    const target = isFixedTab(tabId) ? tabId : 'card-agent';
    setActiveTab(target, { pushHistory: true });
}

export function openReaderDynamicTab({ textId, title, content, text, tags }) {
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
        if (shouldRerender) {
            renderDynamicTabs();
        }
    }

    setActiveTab(tabId, { pushHistory: true });
}

window.__ankiOpenReaderTab = openReaderDynamicTab;

function setActiveTab(tabId, { pushHistory }) {
    if (pushHistory) {
        pushInHistory(tabId);
    }
    activeTabId = tabId;

    const isReaderTab = dynamicTabs.has(tabId);
    const isLibrary = tabId === 'library';
    const isCardAgent = tabId === 'card-agent';

    cardAgentEl.classList.toggle('hidden', !isCardAgent);
    libraryEl.classList.toggle('hidden', !isLibrary);
    readerEl.classList.toggle('hidden', !isReaderTab);

    if (isReaderTab && !readerInitialized) {
        initReader();
        readerInitialized = true;
    }
    if (isReaderTab) {
        const tab = dynamicTabs.get(tabId);
        if (tab?.content) {
            document.dispatchEvent(new CustomEvent('reader:activate-tab', {
                detail: {
                    tabId: tab.id,
                    text: tab.content,
                    tags: tab.tags || [],
                    title: tab.title,
                    sourceLabel: `Bibliothèque · ${tab.title || 'Sans titre'}`,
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

    updateFixedTabActiveState(tabId);
    updateDynamicTabActiveState(tabId);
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
    dynamicTabs.delete(tabId);
    removeFromHistory(tabId);
    renderDynamicTabs();

    if (activeTabId !== tabId) return;
    const fallback = findFallbackTab();
    setActiveTab(fallback, { pushHistory: true });
}

function findFallbackTab() {
    for (let i = activationHistory.length - 1; i >= 0; i--) {
        const tabId = activationHistory[i];
        if (tabId === activeTabId) continue;
        if (isFixedTab(tabId) || dynamicTabs.has(tabId)) {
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
    return tabId === 'card-agent' || tabId === 'library';
}

function activeFixedTabFromHash() {
    return location.hash === '#library' ? 'library' : 'card-agent';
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
        history.replaceState(null, '', tabId === 'library' ? '#library' : '#card-agent');
    });
});

document.addEventListener('library:open-reader-text', event => {
    const detail = event.detail || {};
    if (!detail.textId || (!detail.content && !detail.text)) return;
    openReaderDynamicTab(detail);
});

document.addEventListener('library:text-deleted', event => {
    const textId = event.detail?.textId;
    if (!textId) return;
    const tabId = `reader:${textId}`;
    closeDynamicTab(tabId);
});

switchTab(activeFixedTabFromHash());
window.addEventListener('hashchange', () => switchTab(activeFixedTabFromHash()));
