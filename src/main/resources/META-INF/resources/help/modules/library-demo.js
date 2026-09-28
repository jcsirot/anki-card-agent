export const demoLibraryTextId = 'tutorial-library-demo-text';

export const demoLibraryText = {
    id: demoLibraryTextId,
    title: 'Un week-end à la bibliothèque',
    fileName: 'week-end.txt',
    tags: ['lecture', 'jlpt-n3'],
    createdAt: '2024-01-01T00:00:00.000Z',
    content: [
        '週末の朝、私は近くの図書館へ行きます。図書館は静かで、窓のそばには大きな机があります。',
        'そこで日本語の本を読み、気になった言葉をノートに書きます。分からない言葉は辞書で調べます。',
        '昼ごろに外へ出ると、近くの小さなカフェで休みます。少しずつ読める本が増えてきて、毎週末が楽しみです。',
    ].join('\n\n'),
};

export const demoReaderDocument = {
    paragraphs: [
        {
            sentences: [
                {
                    tokens: [
                        { surface: '週末', reading: 'しゅうまつ', partOfSpeech: '名詞', baseForm: '週末' },
                        { surface: 'の', reading: 'の', partOfSpeech: '助詞', baseForm: 'の' },
                        { surface: '朝', reading: 'あさ', partOfSpeech: '名詞', baseForm: '朝' },
                        { surface: '、', reading: '、', partOfSpeech: '記号', baseForm: '、' },
                        { surface: '私', reading: 'わたし', partOfSpeech: '名詞', baseForm: '私' },
                        { surface: 'は', reading: 'は', partOfSpeech: '助詞', baseForm: 'は' },
                        { surface: '近く', reading: 'ちかく', partOfSpeech: '名詞', baseForm: '近く' },
                        { surface: 'の', reading: 'の', partOfSpeech: '助詞', baseForm: 'の' },
                        { surface: '図書館', reading: 'としょかん', partOfSpeech: '名詞', baseForm: '図書館' },
                        { surface: 'へ', reading: 'へ', partOfSpeech: '助詞', baseForm: 'へ' },
                        { surface: '行きます', reading: 'いきます', partOfSpeech: '動詞', baseForm: '行く' },
                        { surface: '。', reading: '。', partOfSpeech: '記号', baseForm: '。' },
                    ],
                },
                {
                    tokens: [
                        { surface: '図書館', reading: 'としょかん', partOfSpeech: '名詞', baseForm: '図書館' },
                        { surface: 'は', reading: 'は', partOfSpeech: '助詞', baseForm: 'は' },
                        { surface: '静か', reading: 'しずか', partOfSpeech: '形容動詞', baseForm: '静か' },
                        { surface: 'で', reading: 'で', partOfSpeech: '助詞', baseForm: 'で' },
                        { surface: '、', reading: '、', partOfSpeech: '記号', baseForm: '、' },
                        { surface: '窓', reading: 'まど', partOfSpeech: '名詞', baseForm: '窓' },
                        { surface: 'の', reading: 'の', partOfSpeech: '助詞', baseForm: 'の' },
                        { surface: 'そば', reading: 'そば', partOfSpeech: '名詞', baseForm: 'そば' },
                        { surface: 'に', reading: 'に', partOfSpeech: '助詞', baseForm: 'に' },
                        { surface: 'は', reading: 'は', partOfSpeech: '助詞', baseForm: 'は' },
                        { surface: '大きな', reading: 'おおきな', partOfSpeech: '連体詞', baseForm: '大きな' },
                        { surface: '机', reading: 'つくえ', partOfSpeech: '名詞', baseForm: '机' },
                        { surface: 'が', reading: 'が', partOfSpeech: '助詞', baseForm: 'が' },
                        { surface: 'あります', reading: 'あります', partOfSpeech: '動詞', baseForm: 'ある' },
                        { surface: '。', reading: '。', partOfSpeech: '記号', baseForm: '。' },
                    ],
                },
            ],
        },
        {
            sentences: [
                {
                    tokens: [
                        { surface: 'そこで', reading: 'そこで', partOfSpeech: '接続詞', baseForm: 'そこで' },
                        { surface: '日本語', reading: 'にほんご', partOfSpeech: '名詞', baseForm: '日本語' },
                        { surface: 'の', reading: 'の', partOfSpeech: '助詞', baseForm: 'の' },
                        { surface: '本', reading: 'ほん', partOfSpeech: '名詞', baseForm: '本' },
                        { surface: 'を', reading: 'を', partOfSpeech: '助詞', baseForm: 'を' },
                        { surface: '読み', reading: 'よみ', partOfSpeech: '動詞', baseForm: '読む' },
                        { surface: '、', reading: '、', partOfSpeech: '記号', baseForm: '、' },
                        { surface: '気', reading: 'き', partOfSpeech: '名詞', baseForm: '気' },
                        { surface: 'に', reading: 'に', partOfSpeech: '助詞', baseForm: 'に' },
                        { surface: 'なった', reading: 'なった', partOfSpeech: '動詞', baseForm: 'なる' },
                        { surface: '言葉', reading: 'ことば', partOfSpeech: '名詞', baseForm: '言葉' },
                        { surface: 'を', reading: 'を', partOfSpeech: '助詞', baseForm: 'を' },
                        { surface: 'ノート', reading: 'ノート', partOfSpeech: '名詞', baseForm: 'ノート' },
                        { surface: 'に', reading: 'に', partOfSpeech: '助詞', baseForm: 'に' },
                        { surface: '書きます', reading: 'かきます', partOfSpeech: '動詞', baseForm: '書く' },
                        { surface: '。', reading: '。', partOfSpeech: '記号', baseForm: '。' },
                    ],
                },
                {
                    tokens: [
                        { surface: '分からない', reading: 'わからない', partOfSpeech: '動詞', baseForm: '分かる' },
                        { surface: '言葉', reading: 'ことば', partOfSpeech: '名詞', baseForm: '言葉' },
                        { surface: 'は', reading: 'は', partOfSpeech: '助詞', baseForm: 'は' },
                        { surface: '辞書', reading: 'じしょ', partOfSpeech: '名詞', baseForm: '辞書' },
                        { surface: 'で', reading: 'で', partOfSpeech: '助詞', baseForm: 'で' },
                        { surface: '調べます', reading: 'しらべます', partOfSpeech: '動詞', baseForm: '調べる' },
                        { surface: '。', reading: '。', partOfSpeech: '記号', baseForm: '。' },
                    ],
                },
            ],
        },
        {
            sentences: [
                {
                    tokens: [
                        { surface: '昼ごろ', reading: 'ひるごろ', partOfSpeech: '名詞', baseForm: '昼ごろ' },
                        { surface: 'に', reading: 'に', partOfSpeech: '助詞', baseForm: 'に' },
                        { surface: '外', reading: 'そと', partOfSpeech: '名詞', baseForm: '外' },
                        { surface: 'へ', reading: 'へ', partOfSpeech: '助詞', baseForm: 'へ' },
                        { surface: '出る', reading: 'でる', partOfSpeech: '動詞', baseForm: '出る' },
                        { surface: 'と', reading: 'と', partOfSpeech: '助詞', baseForm: 'と' },
                        { surface: '、', reading: '、', partOfSpeech: '記号', baseForm: '、' },
                        { surface: '近く', reading: 'ちかく', partOfSpeech: '名詞', baseForm: '近く' },
                        { surface: 'の', reading: 'の', partOfSpeech: '助詞', baseForm: 'の' },
                        { surface: '小さな', reading: 'ちいさな', partOfSpeech: '連体詞', baseForm: '小さな' },
                        { surface: 'カフェ', reading: 'カフェ', partOfSpeech: '名詞', baseForm: 'カフェ' },
                        { surface: 'で', reading: 'で', partOfSpeech: '助詞', baseForm: 'で' },
                        { surface: '休みます', reading: 'やすみます', partOfSpeech: '動詞', baseForm: '休む' },
                        { surface: '。', reading: '。', partOfSpeech: '記号', baseForm: '。' },
                    ],
                },
                {
                    tokens: [
                        { surface: '少しずつ', reading: 'すこしずつ', partOfSpeech: '副詞', baseForm: '少しずつ' },
                        { surface: '読める', reading: 'よめる', partOfSpeech: '動詞', baseForm: '読む' },
                        { surface: '本', reading: 'ほん', partOfSpeech: '名詞', baseForm: '本' },
                        { surface: 'が', reading: 'が', partOfSpeech: '助詞', baseForm: 'が' },
                        { surface: '増えて', reading: 'ふえて', partOfSpeech: '動詞', baseForm: '増える' },
                        { surface: 'きて', reading: 'きて', partOfSpeech: '動詞', baseForm: 'くる' },
                        { surface: '、', reading: '、', partOfSpeech: '記号', baseForm: '、' },
                        { surface: '毎週末', reading: 'まいしゅうまつ', partOfSpeech: '名詞', baseForm: '毎週末' },
                        { surface: 'が', reading: 'が', partOfSpeech: '助詞', baseForm: 'が' },
                        { surface: '楽しみ', reading: 'たのしみ', partOfSpeech: '名詞', baseForm: '楽しみ' },
                        { surface: 'です', reading: 'です', partOfSpeech: '助動詞', baseForm: 'です' },
                        { surface: '。', reading: '。', partOfSpeech: '記号', baseForm: '。' },
                    ],
                },
            ],
        },
    ],
};

export function demoDictionaryEntries(word) {
    if (word !== '図書館') return [];
    return [{
        word: '図書館',
        readings: ['としょかん'],
        translations: ['bibliothèque'],
        alternateWords: [],
    }];
}
