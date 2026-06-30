import { initReader } from './reader.js';

let readerInitialized = false;

export function switchTab(tab) {
    const cardAgentEl = document.getElementById('tab-card-agent');
    const readerEl = document.getElementById('tab-reader');

    if (tab === 'reader') {
        cardAgentEl.classList.add('hidden');
        readerEl.classList.remove('hidden');
        if (!readerInitialized) {
            initReader();
            readerInitialized = true;
        }
    } else {
        readerEl.classList.add('hidden');
        cardAgentEl.classList.remove('hidden');
    }

    document.querySelectorAll('.tab-link').forEach(link => {
        link.classList.toggle('tab-link--active', link.dataset.tab === tab);
    });
}

function activeTab() {
    return location.hash === '#reader' ? 'reader' : 'card-agent';
}

switchTab(activeTab());

window.addEventListener('hashchange', () => switchTab(activeTab()));
