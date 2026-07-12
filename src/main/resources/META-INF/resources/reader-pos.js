// Mapping of Kuromoji level-1 part-of-speech categories to French labels.
// Categories not listed here (記号, 補助記号, フィラー, その他…) have no label
// and are treated as "other" by callers.
const POS_CATEGORIES = {
    '名詞': { slug: 'noun', fr: 'Nom' },
    '動詞': { slug: 'verb', fr: 'Verbe' },
    '形容詞': { slug: 'adjective', fr: 'Adjectif' },
    '副詞': { slug: 'adverb', fr: 'Adverbe' },
    '助詞': { slug: 'particle', fr: 'Particule' },
    '助動詞': { slug: 'auxiliary', fr: 'Auxiliaire' },
    '接続詞': { slug: 'conjunction', fr: 'Conjonction' },
    '連体詞': { slug: 'adnominal', fr: 'Adnominal' },
    '感動詞': { slug: 'interjection', fr: 'Interjection' },
    '接頭詞': { slug: 'prefix', fr: 'Préfixe' },
};

/**
 * Bilingual display label for a Kuromoji part of speech,
 * e.g. '動詞' → 'Verbe (動詞)'. Returns null for unknown categories.
 */
export function posLabel(pos) {
    const info = POS_CATEGORIES[pos];
    return info ? `${info.fr} (${pos})` : null;
}

/**
 * CSS class slug for a Kuromoji part of speech, e.g. '動詞' → 'verb'.
 * Returns null for unknown categories (no dedicated color).
 */
export function posSlug(pos) {
    return POS_CATEGORIES[pos]?.slug ?? null;
}

/**
 * All known categories as [{pos, slug, fr}], in display order (legend).
 */
export function posCategories() {
    return Object.entries(POS_CATEGORIES).map(([pos, { slug, fr }]) => ({ pos, slug, fr }));
}
