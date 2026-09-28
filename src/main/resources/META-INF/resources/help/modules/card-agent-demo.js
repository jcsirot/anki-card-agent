export const demoSentence = '週末に映画を見ることがある。';

export const demoTokens = [
    { surface: '週末', reading: 'シュウマツ', partOfSpeech: '名詞', baseForm: '週末' },
    { surface: 'に', reading: 'ニ', partOfSpeech: '助詞', baseForm: 'に' },
    { surface: '映画', reading: 'エイガ', partOfSpeech: '名詞', baseForm: '映画' },
    { surface: 'を', reading: 'ヲ', partOfSpeech: '助詞', baseForm: 'を' },
    { surface: '見る', reading: 'ミル', partOfSpeech: '動詞', baseForm: '見る' },
    { surface: 'こと', reading: 'コト', partOfSpeech: '名詞', baseForm: 'こと' },
    { surface: 'が', reading: 'ガ', partOfSpeech: '助詞', baseForm: 'が' },
    { surface: 'ある', reading: 'アル', partOfSpeech: '動詞', baseForm: 'ある' },
    { surface: '。', reading: '。', partOfSpeech: '記号', baseForm: '。' },
];

export const demoVocabularyWords = ['週末', '映画', '見る'];

const demoCard = {
    sentence: demoSentence,
    translation: 'Il m’arrive de regarder des films le week-end.',
    grammar: {
        title: '〜ことがある',
        definition: "Cette structure est utilisée pour indiquer qu'une action se produit occasionnellement ou parfois, exprimant une habitude non régulière ou une expérience ponctuelle.",
        constructionHtml: '<div class="jp-grammar">\n  <span class="jp-pill">V-る</span>\n  <span class="jp-op">+</span>\n  <span>ことがある</span>\n</div>',
    },
    vocabulary: [
        { dictionaryForm: '週末', reading: 'しゅうまつ', partOfSpeech: 'Nom', definition: 'week-end' },
        { dictionaryForm: '映画', reading: 'えいが', partOfSpeech: 'Nom', definition: 'film' },
        { dictionaryForm: '見る', reading: 'みる', partOfSpeech: 'Verbe', definition: 'regarder, voir' },
    ],
};

export function createDemoCard() {
    return {
        ...demoCard,
        grammar: { ...demoCard.grammar },
        vocabulary: demoCard.vocabulary.map(item => ({ ...item })),
    };
}
