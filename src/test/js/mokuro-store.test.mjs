import assert from 'node:assert/strict';
import test from 'node:test';
import { parseMokuro } from '../../main/resources/META-INF/resources/mokuro-format.js';
import {
    createMokuroUploadTarget,
    relativeDirectoryPath,
    resolveMokuroImagePath,
    resolveMokuroVolumeFiles,
    scanDirectoryFiles,
    sha256Hex,
} from '../../main/resources/META-INF/resources/mokuro-store.js';

test('computes a stable SHA-256 fingerprint for a Mokuro file', async () => {
    const file = new Blob(['abc']);

    assert.equal(
        await sha256Hex(file),
        'ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad',
    );
});

test('resolves a Mokuro image under the directory named by volume', () => {
    const document = parseMokuro(JSON.stringify({
        title: 'Volume 1',
        volume: 'vol1',
        pages: [{ img_path: 'image1.jpg', img_width: 800, img_height: 1200, blocks: [] }],
    }), 'vol1.mokuro');
    const volume = { mokuroPath: 'vol1.mokuro' };
    const files = new Map([['vol1/image1.jpg', {}]]);

    assert.equal(resolveMokuroImagePath(volume, document, 'image1.jpg', files), 'vol1/image1.jpg');
});

test('preserves the Mokuro-relative path when the selected folder has a parent directory', () => {
    const document = parseMokuro(JSON.stringify({
        title: 'Volume 1',
        volume: 'vol1',
        pages: [{ img_path: 'image1.jpg', img_width: 800, img_height: 1200, blocks: [] }],
    }), 'series/vol1.mokuro');
    const volume = { mokuroPath: 'series/vol1.mokuro' };
    const files = new Map([['series/vol1/image1.jpg', {}]]);

    assert.equal(resolveMokuroImagePath(volume, document, 'image1.jpg', files), 'series/vol1/image1.jpg');
});

test('scans all files while retaining the selected directory hierarchy', async () => {
    const imageFile = { name: 'image1.jpg', size: 12 };
    const mokuroFile = { name: 'vol1.mokuro', size: 80 };
    const directory = {
        async *entries() {
            yield ['vol1.mokuro', { kind: 'file', async getFile() { return mokuroFile; } }];
            yield ['vol1', {
                kind: 'directory',
                async *entries() {
                    yield ['image1.jpg', { kind: 'file', async getFile() { return imageFile; } }];
                },
            }];
        },
    };

    const files = await scanDirectoryFiles(directory);

    assert.deepEqual(files.map(file => file.path), ['vol1.mokuro', 'vol1/image1.jpg']);
    assert.equal(files[1].file, imageFile);
});

test('removes the file-picker root while preserving the volume image directory', () => {
    const selectedRoot = 'よつばと! (on-going - 15vol)';
    const mokuroPath = relativeDirectoryPath(`${selectedRoot}/vol1.mokuro`);
    const imagePath = relativeDirectoryPath(`${selectedRoot}/vol1/Yotsubato_v01_000-a.jpg`);
    const document = parseMokuro(JSON.stringify({
        title: 'よつばと!',
        volume: 'vol1',
        pages: [{ img_path: 'Yotsubato_v01_000-a.jpg', img_width: 800, img_height: 1200, blocks: [] }],
    }), mokuroPath);
    const files = new Map([[imagePath, {}]]);

    assert.equal(mokuroPath, 'vol1.mokuro');
    assert.equal(imagePath, 'vol1/Yotsubato_v01_000-a.jpg');
    assert.equal(resolveMokuroImagePath({ mokuroPath }, document, document.pages[0].imgPath, files), imagePath);
});

test('builds an individual upload from the Mokuro file and referenced images, ignoring archives', () => {
    const mokuroFile = { size: 80 };
    const imageFile = { size: 120 };
    const archiveFile = { size: 1000 };
    const document = parseMokuro(JSON.stringify({
        title: 'よつばと!',
        volume: 'vol1',
        pages: [{ img_path: 'Yotsubato_v01_000-a.jpg', img_width: 800, img_height: 1200, blocks: [] }],
    }), 'vol1.mokuro');
    const files = new Map([
        ['vol1.mokuro', mokuroFile],
        ['vol1/Yotsubato_v01_000-a.jpg', imageFile],
        ['vol1.zip', archiveFile],
    ]);

    const result = resolveMokuroVolumeFiles('vol1.mokuro', document, files);

    assert.deepEqual(result.files.map(file => file.path), [
        'vol1.mokuro',
        'vol1/Yotsubato_v01_000-a.jpg',
    ]);
    assert.deepEqual(result.imagePaths, ['vol1/Yotsubato_v01_000-a.jpg']);
    assert.deepEqual(result.missingPaths, []);
});

test('creates upload targets with the POST method expected by the API', async () => {
    const originalFetch = globalThis.fetch;
    let requestInit;
    globalThis.fetch = async (_input, init) => {
        requestInit = init;
        return { ok: true, async json() { return { url: '/upload' }; } };
    };
    try {
        await createMokuroUploadTarget('upload-id', 'vol1/image1.jpg');
        assert.equal(requestInit.method, 'POST');
    } finally {
        globalThis.fetch = originalFetch;
    }
});
