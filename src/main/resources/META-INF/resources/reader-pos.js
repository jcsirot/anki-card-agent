// Mapping of Kuromoji level-1 part-of-speech categories to French labels.
// Categories not listed here (記号, 補助記号, フィラー, その他…) have no label
// and are treated as "other" by callers.
const POS_CATEGORIES = {
    '名詞': 'Nom',
    '動詞': 'Verbe',
    '形容詞': 'Adjectif',
    '副詞': 'Adverbe',
    '助詞': 'Particule',
    '助動詞': 'Auxiliaire',
    '接続詞': 'Conjonction',
    '連体詞': 'Adnominal',
    '感動詞': 'Interjection',
    '接頭詞': 'Préfixe',
};

/**
 * Bilingual display label for a Kuromoji part of speech,
 * e.g. '動詞' → 'Verbe (動詞)'. Returns null for unknown categories.
 */
export function posLabel(pos) {
    const fr = POS_CATEGORIES[pos];
    return fr ? `${fr} (${pos})` : null;
}
