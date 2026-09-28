export class MokuroFormatError extends Error {
    constructor(message) {
        super(message);
        this.name = 'MokuroFormatError';
    }
}

export function parseMokuro(raw, sourcePath = 'volume.mokuro') {
    let data;
    try {
        data = JSON.parse(raw);
    } catch (error) {
        throw new MokuroFormatError(`Le fichier ${sourcePath} n'est pas un JSON valide.`);
    }

    if (!data || typeof data !== 'object' || !Array.isArray(data.pages) || data.pages.length === 0) {
        throw new MokuroFormatError(`Le fichier ${sourcePath} ne contient aucune page Mokuro.`);
    }

    const pages = data.pages.map((page, index) => parsePage(page, index, sourcePath));
    return {
        version: typeof data.version === 'string' ? data.version : '',
        title: stringOrEmpty(data.title) || sourcePath.replace(/\.[^.]+$/, ''),
        volume: stringOrEmpty(data.volume),
        titleUuid: stringOrEmpty(data.title_uuid),
        volumeUuid: stringOrEmpty(data.volume_uuid),
        pages,
    };
}

function parsePage(page, index, sourcePath) {
    if (!page || typeof page !== 'object') {
        throw invalidPage(sourcePath, index);
    }

    const imgPath = normalizeRelativePath(page.img_path);
    const imgWidth = positiveNumber(page.img_width);
    const imgHeight = positiveNumber(page.img_height);
    if (!imgPath || !imgWidth || !imgHeight) {
        throw invalidPage(sourcePath, index);
    }

    const blocks = Array.isArray(page.blocks)
        ? page.blocks.map((block, blockIndex) => parseBlock(block, blockIndex, index, sourcePath))
        : [];

    return { imgPath, imgWidth, imgHeight, blocks };
}

function parseBlock(block, blockIndex, pageIndex, sourcePath) {
    if (!block || typeof block !== 'object' || !Array.isArray(block.box) || block.box.length !== 4) {
        throw new MokuroFormatError(
            `Le bloc ${blockIndex + 1} de la page ${pageIndex + 1} dans ${sourcePath} est invalide.`
        );
    }

    const box = block.box.map(Number);
    if (box.some(value => !Number.isFinite(value))) {
        throw new MokuroFormatError(
            `Les coordonnées du bloc ${blockIndex + 1} de la page ${pageIndex + 1} sont invalides.`
        );
    }

    const lines = Array.isArray(block.lines)
        ? block.lines.filter(line => typeof line === 'string')
        : [];
    return {
        box,
        lines,
        text: lines.join('\n'),
        vertical: block.vertical === true,
        fontSize: positiveNumber(block.font_size) || 0,
    };
}

export function normalizeRelativePath(path) {
    if (typeof path !== 'string') {
        return '';
    }
    const normalized = path.replaceAll('\\', '/').trim();
    if (!normalized || normalized.startsWith('/') || /^[a-zA-Z]:\//.test(normalized)) {
        return '';
    }

    const parts = [];
    for (const part of normalized.split('/')) {
        if (!part || part === '.') continue;
        if (part === '..') return '';
        parts.push(part);
    }
    return parts.join('/');
}

export function resolveRelativePath(basePath, relativePath) {
    const base = normalizeRelativePath(basePath);
    const relative = typeof relativePath === 'string'
        ? relativePath.replaceAll('\\', '/').trim()
        : '';
    if (relative.startsWith('/') || /^[a-zA-Z]:\//.test(relative)) {
        return '';
    }

    const parts = base ? base.split('/') : [];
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

export function pageOverlayStyle(block, page) {
    const [left, top, right, bottom] = block.box;
    const width = Math.max(0, right - left);
    const height = Math.max(0, bottom - top);
    const fontSize = block.fontSize > 0
        ? `${Math.max(0.5, (block.fontSize / page.imgWidth) * 100)}cqw`
        : '';

    return {
        left: `${(left / page.imgWidth) * 100}%`,
        top: `${(top / page.imgHeight) * 100}%`,
        width: `${(width / page.imgWidth) * 100}%`,
        height: `${(height / page.imgHeight) * 100}%`,
        fontSize,
    };
}

function positiveNumber(value) {
    const number = Number(value);
    return Number.isFinite(number) && number > 0 ? number : 0;
}

function stringOrEmpty(value) {
    return typeof value === 'string' ? value.trim() : '';
}

function invalidPage(sourcePath, index) {
    return new MokuroFormatError(`La page ${index + 1} dans ${sourcePath} est invalide.`);
}
