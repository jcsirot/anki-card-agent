const DATABASE_NAME = 'anki-card-agent-local-library';
const DATABASE_VERSION = 1;
const STORE_NAME = 'mokuro-volumes';

let databasePromise;
const sessionVolumes = new Map();

export function supportsLocalMokuro() {
    const directoryInput = typeof document !== 'undefined'
        ? document.createElement('input')
        : null;
    const supportsDirectoryInput = directoryInput !== null && 'webkitdirectory' in directoryInput;
    return typeof window !== 'undefined'
        && typeof window.indexedDB !== 'undefined'
        && (typeof window.showDirectoryPicker === 'function' || supportsDirectoryInput);
}

export async function listLocalVolumes() {
    const database = await openDatabase();
    const persisted = await requestAsPromise(
        database.transaction(STORE_NAME, 'readonly').objectStore(STORE_NAME).getAll()
    );
    return [...persisted, ...sessionVolumes.values()];
}

export async function getLocalVolume(id) {
    if (sessionVolumes.has(id)) {
        return sessionVolumes.get(id);
    }
    const database = await openDatabase();
    return requestAsPromise(database.transaction(STORE_NAME, 'readonly').objectStore(STORE_NAME).get(id));
}

export async function saveLocalVolume(volume) {
    const database = await openDatabase();
    const record = {
        ...volume,
        createdAt: volume.createdAt ?? new Date().toISOString(),
        lastPage: Number.isInteger(volume.lastPage) && volume.lastPage >= 0 ? volume.lastPage : 0,
    };
    if (record.files) {
        sessionVolumes.set(record.id, record);
        return record;
    }
    await requestAsPromise(database.transaction(STORE_NAME, 'readwrite').objectStore(STORE_NAME).put(record));
    return record;
}

export async function updateLocalVolumePage(id, lastPage) {
    if (sessionVolumes.has(id)) {
        const record = sessionVolumes.get(id);
        record.lastPage = lastPage;
        return;
    }
    const database = await openDatabase();
    const transaction = database.transaction(STORE_NAME, 'readwrite');
    const store = transaction.objectStore(STORE_NAME);
    const record = await requestAsPromise(store.get(id));
    if (!record) return;
    record.lastPage = lastPage;
    await requestAsPromise(store.put(record));
}

export async function deleteLocalVolume(id) {
    sessionVolumes.delete(id);
    const database = await openDatabase();
    await requestAsPromise(database.transaction(STORE_NAME, 'readwrite').objectStore(STORE_NAME).delete(id));
}

export async function ensureDirectoryPermission(directoryHandle) {
    if (!directoryHandle?.queryPermission) {
        return true;
    }
    let permission = await directoryHandle.queryPermission({ mode: 'read' });
    if (permission === 'granted') {
        return true;
    }
    permission = await directoryHandle.requestPermission({ mode: 'read' });
    return permission === 'granted';
}

export async function scanMokuroFiles(directoryHandle, prefix = '') {
    const files = [];
    for await (const [name, handle] of directoryHandle.entries()) {
        const relativePath = prefix ? `${prefix}/${name}` : name;
        if (handle.kind === 'file' && name.toLowerCase().endsWith('.mokuro')) {
            files.push({ name, path: relativePath, handle });
        } else if (handle.kind === 'directory') {
            files.push(...await scanMokuroFiles(handle, relativePath));
        }
    }
    return files.sort((left, right) => left.path.localeCompare(right.path, 'fr'));
}

export async function readDirectoryFile(directoryHandle, relativePath) {
    const parts = relativePath.split('/').filter(Boolean);
    if (parts.length === 0) {
        throw new Error('Chemin de fichier vide.');
    }

    let current = directoryHandle;
    for (const part of parts.slice(0, -1)) {
        current = await current.getDirectoryHandle(part);
    }
    const fileHandle = await current.getFileHandle(parts.at(-1));
    return fileHandle.getFile();
}

export async function readLocalFile(volume, relativePath) {
    if (volume.files) {
        const file = volume.files.get(relativePath);
        if (file) return file;
        const error = new DOMException(`File not found: ${relativePath}`, 'NotFoundError');
        throw error;
    }
    return readDirectoryFile(volume.directoryHandle, relativePath);
}

async function openDatabase() {
    if (!databasePromise) {
        databasePromise = new Promise((resolve, reject) => {
            const request = indexedDB.open(DATABASE_NAME, DATABASE_VERSION);
            request.onerror = () => reject(request.error);
            request.onsuccess = () => resolve(request.result);
            request.onupgradeneeded = () => {
                request.result.createObjectStore(STORE_NAME, { keyPath: 'id' });
            };
        });
    }
    return databasePromise;
}

function requestAsPromise(request) {
    return new Promise((resolve, reject) => {
        request.onerror = () => reject(request.error);
        request.onsuccess = () => resolve(request.result);
    });
}
