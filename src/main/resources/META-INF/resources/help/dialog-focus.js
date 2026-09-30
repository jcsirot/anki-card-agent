export function trapTabKey(event, focusableElements, activeElement) {
    if (event.key !== 'Tab' || focusableElements.length === 0) return false;

    const first = focusableElements[0];
    const last = focusableElements[focusableElements.length - 1];
    let target = null;

    if (!focusableElements.includes(activeElement)) {
        target = event.shiftKey ? last : first;
    } else if (event.shiftKey && activeElement === first) {
        target = last;
    } else if (!event.shiftKey && activeElement === last) {
        target = first;
    }

    if (!target) return false;
    event.preventDefault();
    target.focus();
    return true;
}
