// Mapping of Kuromoji level-1 part-of-speech categories to French labels.
// Categories not listed here (記号, 補助記号, フィラー, その他…) have no label
// and are treated as "other" by callers.
const POS_CATEGORIES = {
    '名詞': { fr: 'Nom' },
    '動詞': { fr: 'Verbe' },
    '形容詞': { fr: 'Adjectif' },
    '副詞': { fr: 'Adverbe' },
    '助詞': { fr: 'Particule' },
    '助動詞': { fr: 'Auxiliaire' },
    '接続詞': { fr: 'Conjonction' },
    '連体詞': { fr: 'Adnominal' },
    '感動詞': { fr: 'Interjection' },
    '接頭詞': { fr: 'Préfixe' },
};

/**
 * Bilingual display label for a Kuromoji part of speech,
 * e.g. '動詞' → 'Verbe (動詞)'. Returns null for unknown categories.
 */
export function posLabel(pos) {
    const info = POS_CATEGORIES[pos];
    return info ? `${info.fr} (${pos})` : null;
}
