package org.chelonix.anki.agent;

/**
 * Grammar notation rules shared by {@link GrammarAiService} and {@link GrammarDiagramAiService}.
 * <p>
 * Both services must agree on how grammar tokens are written: the diagram service renders the
 * {@code construction} string produced by the grammar service, so a divergence between the two
 * prompts produces a diagram that contradicts the text it illustrates. These constants keep the
 * shared rules in one place — they are compile-time constants and can therefore be concatenated
 * directly into {@code @SystemMessage} annotations.
 */
final class GrammarNotation {

    private GrammarNotation() {}

    /** Rules on how a grammar token must be written, whatever the output format. */
    static final String TOKEN_RULES = """
            - NEVER use a generic placeholder such as "Phrase", "Clause", "Sentence", "Predicate" or "S".
              Always name a specific form: V-る, V-た, V-て, V-ない, V-ば, V-たら, い-Adj, な-Adj, N, etc.
            - For the plain/dictionary form always write V-る (affirmative) or V-ない (negative),
              never V-plain, V-dict or V-base.
            - For the masu stem (連用形) always write V-ます with ます struck through,
              never V-stem, V-masu or V-masu-stem.
            - Make connectors explicit rather than implied: write な-Adj+な, な-Adj+で, な-Adj+だ,
              N+の or N+だ according to what the pattern actually requires before it.
            """;
}
