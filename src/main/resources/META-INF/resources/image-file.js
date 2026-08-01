// ── image-file.js — validation and downscaling of the card image ──
// Pure processing, no DOM of its own: card-image.js owns the UI and surfaces the
// error messages thrown here.

const ACCEPTED_TYPES = ['image/jpeg', 'image/png', 'image/webp'];

const MAX_DIMENSION   = 800;               // longest side, in pixels
const MAX_BYTES       = 2 * 1024 * 1024;   // after processing
const MAX_INPUT_BYTES = 30 * 1024 * 1024;  // refused before decoding
const JPEG_QUALITY    = 0.85;

/**
 * Validate an image file and downscale it if needed.
 *
 * The file is returned untouched when it is already small enough in both
 * dimensions and bytes, so an image that needs nothing keeps its original
 * pixels, name and metadata.
 *
 * @param {File} file – the picked, pasted or dropped file
 * @returns {Promise<{file: File, resized: boolean, width: number, height: number}>}
 * @throws {Error} with a user-facing message when the file is refused
 */
export async function prepareImage(file) {
  if (!ACCEPTED_TYPES.includes(file.type)) {
    throw new Error('Format non supporté. Utilisez une image JPEG, PNG ou WebP.');
  }
  // Guard before decoding: a huge file would freeze the tab in the canvas
  if (file.size > MAX_INPUT_BYTES) {
    throw new Error(`Image trop volumineuse (${formatSize(file.size)}). Maximum ${formatSize(MAX_INPUT_BYTES)}.`);
  }

  // imageOrientation honours the EXIF rotation of phone photos, which a canvas
  // would otherwise drop — leaving portrait shots sideways in Anki.
  let bitmap;
  try {
    bitmap = await createImageBitmap(file, { imageOrientation: 'from-image' });
  } catch {
    throw new Error('Image illisible ou corrompue.');
  }

  try {
    const { width, height } = fitWithin(bitmap.width, bitmap.height);
    const needsProcessing = width !== bitmap.width || height !== bitmap.height || file.size > MAX_BYTES;

    if (!needsProcessing) {
      return { file, resized: false, width, height };
    }

    const canvas = drawToCanvas(bitmap, width, height);
    const type   = outputType(file.type, canvas);
    const blob   = await toBlob(canvas, type);

    if (blob.size > MAX_BYTES) {
      throw new Error(`Image trop lourde après redimensionnement (${formatSize(blob.size)}). Maximum ${formatSize(MAX_BYTES)}.`);
    }

    const processed = new File([blob], renameFor(file.name, type), { type });
    return { file: processed, resized: true, width, height };
  } finally {
    bitmap.close();
  }
}

/** Longest side capped to MAX_DIMENSION, aspect ratio kept, never upscaled. */
function fitWithin(width, height) {
  const longest = Math.max(width, height);
  if (longest <= MAX_DIMENSION) return { width, height };

  const ratio = MAX_DIMENSION / longest;
  return {
    width:  Math.max(1, Math.round(width * ratio)),
    height: Math.max(1, Math.round(height * ratio)),
  };
}

function drawToCanvas(bitmap, width, height) {
  const canvas = document.createElement('canvas');
  canvas.width  = width;
  canvas.height = height;
  canvas.getContext('2d').drawImage(bitmap, 0, 0, width, height);
  return canvas;
}

/**
 * JPEG is far lighter, but it has no alpha channel: re-encoding a transparent
 * image to JPEG would give it a black background in Anki. The format alone is
 * not a reliable signal — most PNG screenshots are fully opaque — so the pixels
 * of the already downscaled canvas are what decides.
 */
function outputType(inputType, canvas) {
  if (inputType === 'image/jpeg') return 'image/jpeg';
  return hasTransparency(canvas) ? 'image/png' : 'image/jpeg';
}

function hasTransparency(canvas) {
  const { data } = canvas.getContext('2d').getImageData(0, 0, canvas.width, canvas.height);
  for (let alpha = 3; alpha < data.length; alpha += 4) {
    if (data[alpha] < 255) return true;
  }
  return false;
}

function toBlob(canvas, type) {
  return new Promise((resolve, reject) => {
    canvas.toBlob(
      blob => blob ? resolve(blob) : reject(new Error("Échec de l'encodage de l'image.")),
      type,
      type === 'image/jpeg' ? JPEG_QUALITY : undefined,
    );
  });
}

/** Keep the base name but line the extension up with the re-encoded content. */
function renameFor(name, type) {
  const ext  = type === 'image/png' ? 'png' : 'jpg';
  const base = name.replace(/\.[^.]+$/, '') || 'image';
  return `${base}.${ext}`;
}

export function formatSize(bytes) {
  return bytes >= 1024 * 1024
    ? `${(bytes / (1024 * 1024)).toFixed(1)} Mo`
    : `${Math.round(bytes / 1024)} Ko`;
}
