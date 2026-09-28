import cardAgent from './modules/card-agent.js';
import library from './modules/library.js';

export const helpModules = [cardAgent, library];

export function getHelpModule(moduleId) {
    return helpModules.find(module => module.id === moduleId) ?? null;
}
