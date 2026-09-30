import assert from 'node:assert/strict';
import { test } from 'node:test';
import { trapTabKey } from '../../main/resources/META-INF/resources/help/dialog-focus.js';

function focusable() {
    return {
        focused: false,
        focus() {
            this.focused = true;
        },
    };
}

function tabEvent(shiftKey = false) {
    return {
        key: 'Tab',
        shiftKey,
        prevented: false,
        preventDefault() {
            this.prevented = true;
        },
    };
}

test('Tab from the last help dialog control wraps to the first', () => {
    const first = focusable();
    const last = focusable();
    const event = tabEvent();

    assert.equal(trapTabKey(event, [first, last], last), true);
    assert.equal(event.prevented, true);
    assert.equal(first.focused, true);
});

test('Shift+Tab from the first help dialog control wraps to the last', () => {
    const first = focusable();
    const last = focusable();
    const event = tabEvent(true);

    assert.equal(trapTabKey(event, [first, last], first), true);
    assert.equal(event.prevented, true);
    assert.equal(last.focused, true);
});

test('Tab focus outside the dialog returns to its first or last control', () => {
    const first = focusable();
    const last = focusable();
    const outside = focusable();
    const forwardEvent = tabEvent();
    const reverseEvent = tabEvent(true);

    assert.equal(trapTabKey(forwardEvent, [first, last], outside), true);
    assert.equal(first.focused, true);
    assert.equal(trapTabKey(reverseEvent, [first, last], outside), true);
    assert.equal(last.focused, true);
});

test('Tab navigation inside the dialog is unchanged except at the boundaries', () => {
    const first = focusable();
    const middle = focusable();
    const last = focusable();
    const event = tabEvent();

    assert.equal(trapTabKey(event, [first, middle, last], middle), false);
    assert.equal(event.prevented, false);
    assert.equal(first.focused, false);
    assert.equal(last.focused, false);
});

test('Focus trapping ignores non-Tab keys and empty dialogs', () => {
    const button = focusable();
    const event = tabEvent();

    assert.equal(trapTabKey({ ...event, key: 'Escape' }, [button], button), false);
    assert.equal(trapTabKey(event, [], null), false);
    assert.equal(event.prevented, false);
});
