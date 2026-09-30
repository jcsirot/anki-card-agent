export const TUTORIAL_SEEN_KEY = 'anki-card-agent:card-agent-tutorial-seen:v1';

export const LIBRARY_TUTORIAL_SEEN_KEY = 'anki-card-agent:library-tutorial-seen:v1';

const TUTORIAL_SEEN_KEYS = {
    'card-agent': TUTORIAL_SEEN_KEY,
    library: LIBRARY_TUTORIAL_SEEN_KEY,
};

function tutorialSeenKey(moduleId) {
    return TUTORIAL_SEEN_KEYS[moduleId] ?? `anki-card-agent:${moduleId}-tutorial-seen:v1`;
}

export function hasSeenTutorial(storage, moduleId = 'card-agent') {
    return storage.getItem(tutorialSeenKey(moduleId)) === 'true';
}

export function shouldStartTutorialAutomatically(storage, moduleId = 'card-agent') {
    return !hasSeenTutorial(storage, moduleId);
}

export function canSendCard(isTutorialDemo) {
    return !isTutorialDemo;
}

export function markTutorialSeen(storage, moduleId = 'card-agent') {
    storage.setItem(tutorialSeenKey(moduleId), 'true');
}
