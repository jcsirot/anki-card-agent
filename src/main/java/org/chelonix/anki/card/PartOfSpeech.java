package org.chelonix.anki.card;

/**
 * Part of speech for a Japanese vocabulary item.
 * Limited to the most common categories relevant to language learners.
 */
public enum PartOfSpeech {
    VERB_TRANSITIVE,    // 他動詞 — transitive verb (takes a direct object)
    VERB_INTRANSITIVE,  // 自動詞 — intransitive verb
    VERB_SURU,          // する動詞 — verbal noun used with する (e.g. 勉強する)
    ADJ_I,              // い形容詞 — i-adjective
    ADJ_NA,             // な形容詞 — na-adjective
    NOUN,               // 名詞 — noun
    ADVERB,             // 副詞 — adverb
    EXPRESSION,         // 表現 — set expression or idiomatic phrase
    OTHER               // その他 — anything else
}
