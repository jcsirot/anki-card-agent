import assert from 'node:assert/strict';
import { test } from 'node:test';

const authUrl = new URL('../../main/resources/META-INF/resources/auth.js', import.meta.url);
const { getInitials, isSecurePictureUrl, setUserAvatar } = await import(`${authUrl.href}?test=${Math.random()}`);

function element() {
    const classes = new Set();
    return {
        classList: {
            contains: name => classes.has(name),
            add: (...names) => names.forEach(name => classes.add(name)),
            remove: (...names) => names.forEach(name => classes.delete(name)),
        },
        removeAttribute(name) {
            if (name === 'src') this.src = '';
        },
        src: '',
        textContent: '',
        onload: null,
        onerror: null,
    };
}

test('initials are derived from email name parts and safely handle empty input', () => {
    assert.equal(getInitials('alice.smith@example.com'), 'AS');
    assert.equal(getInitials('alice@example.com'), 'AL');
    assert.equal(getInitials(''), '?');
});

test('only absolute HTTPS profile images are accepted', () => {
    assert.equal(isSecurePictureUrl('https://example.com/avatar.png'), true);
    assert.equal(isSecurePictureUrl('http://example.com/avatar.png'), false);
    assert.equal(isSecurePictureUrl('/avatar.png'), false);
    assert.equal(isSecurePictureUrl(null), false);
});

test('missing or failed pictures leave the initials avatar visible', () => {
    const image = element();
    const initials = element();
    globalThis.document = {
        getElementById: id => id === 'user-avatar' ? image : initials,
    };

    setUserAvatar('alice.smith@example.com', null);
    assert.equal(initials.textContent, 'AS');
    assert.equal(initials.classList.contains('hidden'), false);
    assert.equal(image.src, '');

    setUserAvatar('alice@example.com', 'https://example.com/avatar.png');
    assert.equal(image.src, 'https://example.com/avatar.png');
    image.onload();
    assert.equal(image.classList.contains('hidden'), false);
    assert.equal(initials.classList.contains('hidden'), true);

    setUserAvatar('alice@example.com', 'https://example.com/missing-avatar.png');
    image.onerror();
    assert.equal(initials.textContent, 'AL');
    assert.equal(initials.classList.contains('hidden'), false);
    assert.equal(image.classList.contains('hidden'), true);
});
