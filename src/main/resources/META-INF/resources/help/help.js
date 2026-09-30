import { closeConfigPage } from '../config-page.js';
import { switchTab } from '../tabs.js';
import { helpModules, getHelpModule } from './catalog.js';
import {
    markTutorialSeen,
    shouldStartTutorialAutomatically,
} from './state.js';
import { demoLibraryTextId } from './modules/library-demo.js';
import { trapTabKey } from './dialog-focus.js';

const HELP_FOCUSABLE_SELECTOR = 'a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

let initialized = false;
let startupPromise = Promise.resolve();
let resolveStartup = null;
let startupPending = false;
let activeModule = helpModules[0];
let activeMode = 'guide';
let tutorialState = null;
let helpReturnFocus = null;

const helpCenter = document.getElementById('help-center');
const helpContent = document.getElementById('help-center-content');
const tutorialPanel = document.getElementById('tutorial-panel');
const tutorialTitle = document.getElementById('tutorial-title');
const tutorialDescription = document.getElementById('tutorial-description');
const tutorialProgress = document.getElementById('tutorial-progress');
const tutorialPreviousBtn = document.getElementById('tutorial-previous-btn');
const tutorialNextBtn = document.getElementById('tutorial-next-btn');
const tutorialSkipBtn = document.getElementById('tutorial-skip-btn');

export function initHelp() {
    if (initialized) return startupPromise;
    initialized = true;

    renderModuleNavigation();
    document.getElementById('help-open-btn').addEventListener('click', openHelpCenter);
    document.getElementById('help-close-btn').addEventListener('click', closeHelpCenter);
    helpCenter.addEventListener('click', event => {
        if (event.target === helpCenter) closeHelpCenter();
    });
    document.getElementById('help-module-nav').addEventListener('click', event => {
        const button = event.target.closest('[data-help-module]');
        if (!button) return;
        const module = getHelpModule(button.dataset.helpModule);
        if (!module) return;
        activeModule = module;
        renderModuleNavigation();
        renderHelpContent();
    });
    document.querySelectorAll('[data-help-mode]').forEach(button => {
        button.addEventListener('click', () => {
            activeMode = button.dataset.helpMode;
            renderHelpContent();
        });
    });
    helpContent.addEventListener('click', event => {
        const startButton = event.target.closest('[data-start-tutorial]');
        if (!startButton) return;
        startTutorial(activeModule.id);
    });

    tutorialPreviousBtn.addEventListener('click', () => moveTutorial(-1));
    tutorialNextBtn.addEventListener('click', () => {
        if (!tutorialState) {
            hideTutorialPanel();
            return;
        }
        if (tutorialState.index === tutorialState.module.tutorial.length - 1) {
            finishTutorial();
        } else {
            moveTutorial(1);
        }
    });
    tutorialSkipBtn.addEventListener('click', finishTutorial);
    document.getElementById('tutorial-close-btn').addEventListener('click', finishTutorial);
    document.addEventListener('keydown', event => {
        if (!helpCenter.classList.contains('hidden')) {
            if (event.key === 'Tab') {
                const focusableElements = [...helpCenter.querySelectorAll(HELP_FOCUSABLE_SELECTOR)]
                    .filter(element =>
                        element.getClientRects().length > 0
                        && !element.closest('[inert], [aria-hidden="true"]')
                    );
                trapTabKey(event, focusableElements, document.activeElement);
            } else if (event.key === 'Escape') {
                closeHelpCenter();
            }
            return;
        }
        if (event.key === 'Escape' && !tutorialPanel.classList.contains('hidden')) {
            finishTutorial();
        }
    });
    document.addEventListener('app:tab-activated', event => {
        if (event.detail?.tabId === 'library') {
            maybeStartLibraryTutorialAutomatically();
        }
    });

    renderHelpContent();

    if (shouldStartTutorialAutomaticallyWithStatus('card-agent')) {
        startInitialTutorial('card-agent');
    } else if (
        !document.getElementById('tab-library').classList.contains('hidden')
        && shouldStartTutorialAutomaticallyWithStatus('library')
    ) {
        startInitialTutorial('library');
    }

    return startupPromise;
}

function openHelpCenter() {
    helpReturnFocus = document.activeElement;
    helpCenter.classList.remove('hidden');
    renderHelpContent();
    document.getElementById('help-close-btn').focus();
    if (tutorialState) finishTutorial();
}

function closeHelpCenter() {
    helpCenter.classList.add('hidden');
    if (helpReturnFocus?.isConnected) helpReturnFocus.focus();
    helpReturnFocus = null;
    resolveStartupIfReady();
}

function shouldStartTutorialAutomaticallyWithStatus(moduleId) {
    try {
        return shouldStartTutorialAutomatically(window.localStorage, moduleId);
    } catch (error) {
        console.warn(`[help] Could not read ${moduleId} tutorial state`, error);
        showHelpStatus('Le navigateur ne permet pas de lire la mémorisation du tutoriel. Il pourra réapparaître lors de votre prochaine visite.');
        return true;
    }
}

function startInitialTutorial(moduleId) {
    startupPending = true;
    startupPromise = new Promise(resolve => {
        resolveStartup = resolve;
    });
    startTutorial(moduleId);
}

function maybeStartLibraryTutorialAutomatically() {
    if (tutorialState || !helpCenter.classList.contains('hidden')) return;
    if (document.getElementById('tab-library').classList.contains('hidden')) return;
    if (!shouldStartTutorialAutomaticallyWithStatus('library')) return;
    startTutorial('library');
}

function renderModuleNavigation() {
    const nav = document.getElementById('help-module-nav');
    nav.replaceChildren();

    for (const module of helpModules) {
        const button = document.createElement('button');
        button.type = 'button';
        button.className = 'help-module-btn';
        button.dataset.helpModule = module.id;
        button.textContent = module.title;
        button.setAttribute('aria-current', module.id === activeModule.id ? 'page' : 'false');
        nav.appendChild(button);
    }
}

function renderHelpContent() {
    document.querySelectorAll('[data-help-mode]').forEach(button => {
        const selected = button.dataset.helpMode === activeMode;
        button.classList.toggle('help-mode-btn--active', selected);
        button.setAttribute('aria-selected', String(selected));
    });

    helpContent.replaceChildren();
    if (activeMode === 'tutorial') {
        renderTutorialIntroduction();
        return;
    }

    for (const section of activeModule.guide) {
        const sectionEl = document.createElement('section');
        sectionEl.className = 'help-guide-section';
        const heading = document.createElement('h3');
        heading.textContent = section.title;
        sectionEl.appendChild(heading);

        for (const block of section.blocks) {
            if (block.type === 'paragraph') {
                const paragraph = document.createElement('p');
                paragraph.textContent = block.text;
                sectionEl.appendChild(paragraph);
            } else if (block.type === 'list') {
                const list = document.createElement('ul');
                for (const item of block.items) {
                    const listItem = document.createElement('li');
                    listItem.textContent = item;
                    list.appendChild(listItem);
                }
                sectionEl.appendChild(list);
            } else if (block.type === 'code') {
                const code = document.createElement('pre');
                code.textContent = block.text;
                sectionEl.appendChild(code);
            } else if (block.type === 'link') {
                const link = document.createElement('a');
                link.href = block.href;
                link.target = '_blank';
                link.rel = 'noopener noreferrer';
                link.textContent = block.text;
                sectionEl.appendChild(link);
            } else {
                throw new Error(`Type de contenu d’aide non pris en charge : ${block.type}`);
            }
        }
        helpContent.appendChild(sectionEl);
    }
}

function renderTutorialIntroduction() {
    const heading = document.createElement('h3');
    heading.textContent = `Tutoriel : ${activeModule.title}`;
    const summary = document.createElement('p');
    summary.textContent = activeModule.summary;
    const details = document.createElement('p');
    details.textContent = activeModule.id === 'card-agent'
        ? `Le parcours contient ${activeModule.tutorial.length} étapes avec une phrase et des résultats d’exemple locaux. Aucun appel réseau n’est effectué.`
        : `Le parcours contient ${activeModule.tutorial.length} étapes. Vous pouvez avancer sans effectuer les actions.`;
    const startButton = document.createElement('button');
    startButton.type = 'button';
    startButton.className = 'btn-primary';
    startButton.dataset.startTutorial = 'true';
    startButton.textContent = 'Lancer le tutoriel';
    helpContent.append(heading, summary, details, startButton);
}

function startTutorial(moduleId) {
    const module = getHelpModule(moduleId);
    if (!module || tutorialState) return;
    tutorialState = { module, index: 0 };
    activeModule = module;

    if (module.id === 'library') {
        switchTab('library');
    } else {
        closeConfigPage();
        switchTab('card-agent');
    }
    helpCenter.classList.add('hidden');
    if (module.id === 'card-agent') {
        document.dispatchEvent(new CustomEvent('tutorial:demo-start'));
    } else if (module.id === 'library') {
        document.dispatchEvent(new CustomEvent('tutorial:library-demo-start'));
    }
    renderTutorialStep();
    tutorialNextBtn.focus();
}

function moveTutorial(offset) {
    if (!tutorialState) return;
    const nextIndex = tutorialState.index + offset;
    if (nextIndex < 0 || nextIndex >= tutorialState.module.tutorial.length) return;
    tutorialState.index = nextIndex;
    renderTutorialStep();
}

function renderTutorialStep() {
    clearHighlightedTargets();
    const { module, index } = tutorialState;
    const step = module.tutorial[index];

    if (module.id === 'card-agent' && step.demoStage) {
        document.dispatchEvent(new CustomEvent('tutorial:demo-stage', {
            detail: { stage: step.demoStage },
        }));
    } else if (module.id === 'library' && step.demoStage) {
        document.dispatchEvent(new CustomEvent('tutorial:library-demo-stage', {
            detail: { stage: step.demoStage, textId: demoLibraryTextId },
        }));
    }

    tutorialPanel.classList.remove('hidden');
    tutorialProgress.textContent = `${module.title} · ${index + 1} / ${module.tutorial.length}`;
    tutorialTitle.textContent = step.title;
    tutorialDescription.textContent = step.description;
    tutorialPreviousBtn.classList.toggle('hidden', index === 0);
    tutorialNextBtn.textContent = index === module.tutorial.length - 1 ? 'Terminer' : 'Suivant';
    tutorialSkipBtn.classList.remove('hidden');

    if (!step.target) return;
    const matchingTargets = step.targetFirstOnly
        ? [document.querySelector(step.target)].filter(Boolean)
        : [...document.querySelectorAll(step.target)];
    const targets = matchingTargets.filter(isVisible);
    if (targets.length === 0) return;
    targets.forEach(target => target.classList.add('help-highlight'));
    targets[0].scrollIntoView?.({ behavior: 'smooth', block: 'center' });
}

function isVisible(element) {
    if (!element || element.closest('.hidden')) return false;
    return element.getClientRects().length > 0;
}

function clearHighlightedTargets() {
    document.querySelectorAll('.help-highlight').forEach(element => element.classList.remove('help-highlight'));
}

function finishTutorial() {
    if (!tutorialState) {
        hideTutorialPanel();
        return;
    }

    const finishedModuleId = tutorialState.module.id;
    try {
        markTutorialSeen(window.localStorage, finishedModuleId);
    } catch (error) {
        console.warn(`[help] Could not save ${finishedModuleId} tutorial state`, error);
        showHelpStatus('Le navigateur n’a pas pu mémoriser que le tutoriel a été vu ; il pourra réapparaître lors de votre prochaine visite.');
    }

    if (tutorialState.module.id === 'card-agent') {
        document.dispatchEvent(new CustomEvent('tutorial:demo-stop'));
    } else if (tutorialState.module.id === 'library') {
        document.dispatchEvent(new CustomEvent('tutorial:library-demo-stop', {
            detail: { textId: demoLibraryTextId },
        }));
    }
    tutorialState = null;
    hideTutorialPanel({ resolveStartup: false });
    if (finishedModuleId !== 'library' && maybeStartLibraryTutorialAutomatically()) return;
    resolveStartupIfReady();
}

function hideTutorialPanel({ resolveStartup = true } = {}) {
    clearHighlightedTargets();
    tutorialPanel.classList.add('hidden');
    if (helpCenter.classList.contains('hidden')) {
        document.getElementById('help-open-btn').focus();
    }
    if (resolveStartup) resolveStartupIfReady();
}

function resolveStartupIfReady() {
    if (!startupPending || !tutorialPanel.classList.contains('hidden') || !helpCenter.classList.contains('hidden')) return;
    startupPending = false;
    resolveStartup?.();
    resolveStartup = null;
}

function showHelpStatus(message) {
    const status = document.getElementById('help-status');
    status.textContent = message;
    status.classList.remove('hidden');
}
