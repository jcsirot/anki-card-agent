import { apiFetch } from './api-client.js';

export function supportsMokuroDirectoryImport() {
    const directoryInput = typeof document !== 'undefined'
        ? document.createElement('input')
        : null;
    return typeof window !== 'undefined'
        && (typeof window.showDirectoryPicker === 'function'
            || (directoryInput !== null && 'webkitdirectory' in directoryInput));
}

export async function listMokuroVolumes() {
    const response = await apiFetch('/api/mokuro/volumes');
    if (!response.ok) {
        throw new Error(await errorMessage(response, 'Impossible de charger les volumes Mokuro.'));
    }
    return response.json();
}

export async function sha256Hex(file) {
    if (!globalThis.crypto?.subtle) {
        throw new Error('Le calcul de l’empreinte .mokuro nécessite une connexion sécurisée.');
    }
    const digest = await globalThis.crypto.subtle.digest('SHA-256', await file.arrayBuffer());
    return [...new Uint8Array(digest)]
        .map(byte => byte.toString(16).padStart(2, '0'))
        .join('');
}

export async function getMokuroVolume(id) {
    const response = await apiFetch(`/api/mokuro/volumes/${encodeURIComponent(id)}`);
    if (!response.ok) {
        throw new Error(await errorMessage(response, 'Impossible d’ouvrir ce volume Mokuro.'));
    }
    return response.json();
}

export async function beginMokuroUpload(mokuroPath, files) {
    const response = await apiFetch('/api/mokuro/uploads', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
            mokuroPath,
            files: files.map(file => ({ path: file.path, sizeBytes: file.file.size })),
        }),
    });
    if (!response.ok) {
        throw new Error(await errorMessage(response, 'Impossible de préparer l’import Mokuro.'));
    }
    return response.json();
}

export async function createMokuroUploadTarget(uploadId, path) {
    const query = new URLSearchParams({ path });
    const response = await apiFetch(
        `/api/mokuro/uploads/${encodeURIComponent(uploadId)}/target?${query}`,
        { method: 'POST' }
    );
    if (!response.ok) {
        throw new Error(await errorMessage(response, 'Impossible de préparer le téléversement d’un fichier.'));
    }
    return response.json();
}

export function uploadMokuroFile(target, file, onProgress) {
    const uploadUrl = new URL(target.url, window.location.href);
    if (uploadUrl.origin !== window.location.origin) {
        if (uploadUrl.protocol !== 'https:' || uploadUrl.hostname !== 'storage.googleapis.com') {
            throw new Error('Google Cloud Storage a renvoyé une destination de téléversement invalide.');
        }
        return uploadGcsFile(uploadUrl.href, file, onProgress);
    }
    return uploadLocalFile(uploadUrl.href, file, onProgress);
}

function uploadLocalFile(url, file, onProgress) {
    return new Promise((resolve, reject) => {
        const request = new XMLHttpRequest();
        request.open('PUT', url);
        request.setRequestHeader('Content-Type', 'application/octet-stream');
        request.upload.addEventListener('progress', event => {
            if (event.lengthComputable) {
                onProgress?.(event.loaded, event.total);
            }
        });
        request.addEventListener('load', () => {
            if (request.status >= 200 && request.status < 300) {
                resolve();
                return;
            }
            reject(new Error('Impossible de téléverser un fichier du volume.'));
        });
        request.addEventListener('error', () => reject(new Error('Échec réseau pendant le téléversement.')));
        request.addEventListener('abort', () => reject(new Error('Téléversement interrompu.')));
        request.send(file);
    });
}

async function uploadGcsFile(url, file, onProgress) {
    const chunkSize = 8 * 1024 * 1024;
    let offset = 0;
    while (offset < file.size) {
        const end = Math.min(offset + chunkSize, file.size);
        try {
            const result = await sendGcsChunk(url, file.slice(offset, end), offset, end, file.size, onProgress);
            if (result.complete) return;
            if (result.nextOffset <= offset) {
                throw new Error('Google Cloud Storage n’a confirmé aucun octet téléversé.');
            }
            offset = result.nextOffset;
        } catch (error) {
            const result = await queryGcsOffset(url, file.size);
            if (result.complete) return;
            if (result.nextOffset <= offset) throw error;
            offset = result.nextOffset;
        }
    }
}

function sendGcsChunk(url, chunk, start, end, totalSize, onProgress) {
    return new Promise((resolve, reject) => {
        const request = new XMLHttpRequest();
        request.open('PUT', url);
        request.setRequestHeader('Content-Type', 'application/octet-stream');
        request.setRequestHeader('Content-Range', `bytes ${start}-${end - 1}/${totalSize}`);
        request.upload.addEventListener('progress', event => {
            if (event.lengthComputable) {
                onProgress?.(start + event.loaded, totalSize);
            }
        });
        request.addEventListener('load', () => {
            if (request.status === 200 || request.status === 201) {
                resolve({ complete: true, nextOffset: totalSize });
            } else if (request.status === 308) {
                resolve({ complete: false, nextOffset: acknowledgedOffset(request) });
            } else {
                reject(new Error('Google Cloud Storage a refusé un bloc du fichier.'));
            }
        });
        request.addEventListener('error', () => reject(new Error('Échec réseau pendant le téléversement.')));
        request.addEventListener('abort', () => reject(new Error('Téléversement interrompu.')));
        request.send(chunk);
    });
}

function queryGcsOffset(url, totalSize) {
    return new Promise((resolve, reject) => {
        const request = new XMLHttpRequest();
        request.open('PUT', url);
        request.setRequestHeader('Content-Range', `bytes */${totalSize}`);
        request.addEventListener('load', () => {
            if (request.status === 200 || request.status === 201) {
                resolve({ complete: true, nextOffset: totalSize });
            } else if (request.status === 308) {
                resolve({ complete: false, nextOffset: acknowledgedOffset(request) });
            } else {
                reject(new Error('Impossible de reprendre le téléversement interrompu.'));
            }
        });
        request.addEventListener('error', () => reject(new Error('Impossible de reprendre le téléversement interrompu.')));
        request.send();
    });
}

function acknowledgedOffset(request) {
    const range = request.getResponseHeader('Range') || '';
    const match = range.match(/bytes=0-(\d+)/i);
    return match ? Number.parseInt(match[1], 10) + 1 : 0;
}

export async function completeMokuroUpload(uploadId) {
    const response = await apiFetch(`/api/mokuro/uploads/${encodeURIComponent(uploadId)}/complete`, {
        method: 'POST',
    });
    if (!response.ok) {
        throw new Error(await errorMessage(response, 'Impossible de valider le volume Mokuro.'));
    }
    return response.json();
}

export async function cancelMokuroUpload(uploadId) {
    const response = await apiFetch(`/api/mokuro/uploads/${encodeURIComponent(uploadId)}`, {
        method: 'DELETE',
    });
    if (!response.ok) {
        throw new Error(await errorMessage(response, 'Impossible d’annuler l’import Mokuro.'));
    }
}

export async function deleteMokuroVolume(id) {
    const response = await apiFetch(`/api/mokuro/volumes/${encodeURIComponent(id)}`, {
        method: 'DELETE',
    });
    if (!response.ok) {
        throw new Error(await errorMessage(response, 'Impossible de supprimer ce volume.'));
    }
}

export async function updateMokuroVolumePage(id, lastPage) {
    const response = await apiFetch(`/api/mokuro/volumes/${encodeURIComponent(id)}/last-page`, {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ lastPage }),
    });
    if (!response.ok) {
        throw new Error(await errorMessage(response, 'Impossible d’enregistrer la page du volume.'));
    }
}

export async function readMokuroVolumeFile(volumeId, path) {
    const query = new URLSearchParams({ path });
    const response = await apiFetch(
        `/api/mokuro/volumes/${encodeURIComponent(volumeId)}/file?${query}`
    );
    if (!response.ok) {
        if (response.status === 404) {
            const error = new DOMException(`File not found: ${path}`, 'NotFoundError');
            throw error;
        }
        throw new Error(await errorMessage(response, 'Impossible de lire un fichier du volume.'));
    }
    return response.blob();
}

export async function scanDirectoryFiles(directoryHandle, prefix = '') {
    const files = [];
    for await (const [name, handle] of directoryHandle.entries()) {
        const relativePath = prefix ? `${prefix}/${name}` : name;
        if (handle.kind === 'file') {
            files.push({ name, path: relativePath, file: await handle.getFile() });
        } else if (handle.kind === 'directory') {
            files.push(...await scanDirectoryFiles(handle, relativePath));
        }
    }
    return files.sort((left, right) => left.path.localeCompare(right.path, 'fr'));
}

export function relativeDirectoryPath(path) {
    const normalized = normalizeRelativePath(path);
    const rootSeparator = normalized.indexOf('/');
    return rootSeparator < 0 ? normalized : normalized.slice(rootSeparator + 1);
}

export function resolveMokuroVolumeFiles(mokuroPath, mokuroDocument, browserFiles) {
    const uploadFiles = new Map();
    const missingPaths = [];
    const imagePaths = new Set();
    const mokuroFile = browserFiles.get(mokuroPath);
    if (mokuroFile) {
        uploadFiles.set(mokuroPath, mokuroFile);
    } else {
        missingPaths.push(mokuroPath);
    }

    for (const page of mokuroDocument.pages) {
        const imagePath = resolveMokuroImagePath(
            { mokuroPath },
            mokuroDocument,
            page.imgPath,
            browserFiles
        );
        if (!imagePath) {
            missingPaths.push(page.imgPath);
            continue;
        }
        imagePaths.add(imagePath);
        uploadFiles.set(imagePath, browserFiles.get(imagePath));
    }

    return {
        files: [...uploadFiles].map(([path, file]) => ({ path, file })),
        imagePaths: [...imagePaths],
        missingPaths,
    };
}

export function resolveMokuroImagePath(volume, mokuroDocument, imagePath, files) {
    const mokuroPath = normalizeRelativePath(volume.mokuroPath);
    const mokuroParts = mokuroPath.split('/');
    mokuroParts.pop();
    const mokuroDirectory = mokuroParts.join('/');
    const mokuroStem = mokuroPath.split('/').at(-1).replace(/\.mokuro$/i, '');
    const volumeName = normalizeRelativePath(mokuroDocument.volume);
    const volumeImagePath = [volumeName, imagePath].filter(Boolean).join('/');
    const candidates = [
        resolveRelativePath('', imagePath),
        resolveRelativePath(mokuroDirectory, imagePath),
        resolveRelativePath(volumeName, imagePath),
        resolveRelativePath(mokuroDirectory, volumeImagePath),
        resolveRelativePath(mokuroDirectory, [mokuroStem, imagePath].filter(Boolean).join('/')),
    ].filter(Boolean);
    return [...new Set(candidates)].find(path => files.has(path)) || '';
}

function normalizeRelativePath(path) {
    if (typeof path !== 'string') return '';
    const normalized = path.replaceAll('\\', '/').trim();
    if (!normalized || normalized.startsWith('/') || /^[a-zA-Z]:\//.test(normalized)) return '';
    const parts = [];
    for (const part of normalized.split('/')) {
        if (!part || part === '.') continue;
        if (part === '..') return '';
        parts.push(part);
    }
    return parts.join('/');
}

function resolveRelativePath(basePath, relativePath) {
    const relative = typeof relativePath === 'string'
        ? relativePath.replaceAll('\\', '/').trim()
        : '';
    if (relative.startsWith('/') || /^[a-zA-Z]:\//.test(relative)) return '';
    const parts = normalizeRelativePath(basePath).split('/').filter(Boolean);
    for (const part of relative.split('/')) {
        if (!part || part === '.') continue;
        if (part === '..') {
            if (parts.length === 0) return '';
            parts.pop();
        } else {
            parts.push(part);
        }
    }
    return parts.join('/');
}

async function errorMessage(response, fallback) {
    try {
        const body = await response.json();
        if (body?.error) {
            if (body.requestedBytes && body.quotaBytes) {
                return `${body.error} (${formatBytes(body.usedBytes)} utilisés sur ${formatBytes(body.quotaBytes)}).`;
            }
            return body.error;
        }
    } catch {
        // Use the fallback when an error response is not JSON.
    }
    return fallback;
}

function formatBytes(bytes) {
    return new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 1 }).format(bytes / (1024 ** 3)) + ' Go';
}
