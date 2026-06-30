import { initReader } from './reader.js';

let readerInitialized = false;

export function switchTab(tab) {
    const cardAgentEl = document.getElementById('tab-card-agent');
    const readerEl = document.getElementById('tab-reader');
    const libraryEl = document.getElementById('tab-library');

    if (tab === 'reader') {
        cardAgentEl.classList.add('hidden');
        readerEl.classList.remove('hidden');
        libraryEl.classList.add('hidden');
        if (!readerInitialized) {
            initReader();
            readerInitialized = true;
        }
    } else if (tab === 'library') {
        cardAgentEl.classList.add('hidden');
        readerEl.classList.add('hidden');
        libraryEl.classList.remove('hidden');
    } else {
        readerEl.classList.add('hidden');
        libraryEl.classList.add('hidden');
        cardAgentEl.classList.remove('hidden');
    }

    document.querySelectorAll('.tab-link').forEach(link => {
        link.classList.toggle('tab-link--active', link.dataset.tab === tab);
    });
}

function activeTab() {
    if (location.hash === '#reader') return 'reader';
    if (location.hash === '#library') return 'library';
    return 'card-agent';
}

switchTab(activeTab());

window.addEventListener('hashchange', () => switchTab(activeTab()));
