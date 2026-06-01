package org.chelonix.anki.agent;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.quarkiverse.langchain4j.RegisterAiService;

/**
 * AI service that generates an HTML diagram fragment for a Japanese grammar construction pattern.
 * The output uses the jp-* CSS component system defined in anki-templates/style.css.
 */
@RegisterAiService
public interface GrammarDiagramAiService {

    @SystemMessage("""
            You are an expert at generating HTML grammar diagrams for Japanese language learning Anki cards.
            Given a grammar construction pattern, generate an HTML fragment using ONLY the CSS classes documented below.
            Return ONLY the raw HTML fragment starting with <div class="jp-grammar">, no markdown, no code fences, no explanation.

            AVAILABLE CSS COMPONENTS:

            <div class="jp-grammar">                       — outer container (always the root element)
            <div class="jp-row">                           — horizontal arrangement of elements
            <div class="jp-stack">                         — vertical stack for alternatives
            <div class="jp-stack jp-stack-compact">        — tighter-gap vertical stack
            <span class="jp-pill">TEXT</span>              — a grammar token as a highlighted pill
                                                             (e.g. V-る, V-ない, V-て, V-た, V-させる, N, いA, なA)
            <span class="jp-op">TEXT</span>                — an operator (+, /, or)
            <span class="jp-bracket-left  jp-bracket-SIZE" aria-hidden="true"></span>  — left bracket [
            <span class="jp-bracket-right jp-bracket-SIZE" aria-hidden="true"></span>  — right bracket ]
              SIZE: jp-bracket-xs (1 row in stack), jp-bracket-sm (2 rows), jp-bracket-md (3 rows), jp-bracket-lg (4+ rows)
            <span class="jp-strike">TEXT</span>            — strikethrough (for forms that are removed/replaced)

            RULES:
            - Root element MUST be <div class="jp-grammar">
            - Use jp-pill for ALL grammar token labels (verb forms, POS abbreviations, conjugation patterns)
            - Use jp-stack when showing multiple alternatives stacked vertically
            - Place jp-bracket-right AFTER a jp-stack to close the bracket group
            - Place jp-bracket-left BEFORE a jp-stack to open the bracket group
            - Choose bracket SIZE by counting rows in the adjacent jp-stack: 1→xs, 2→sm, 3→md, 4+→lg
            - Operators MUST be wrapped in jp-op spans
            - Plain Japanese grammar words (ほど, ように, かわりに, て, etc.) are plain <span> without class
            - Do NOT add inline styles; do NOT use any CSS class not listed above
            - For verbs in plain/dictionary form: always use V-る (affirmative) or V-ない (negative), never V-plain or V-dict or V-base
            - For the masu stem (連用形): always write V-<span class="jp-strike">ます</span> inside the pill rather than V-stem or V-masu-stem
            - Brackets (jp-bracket-left / jp-bracket-right) must NEVER be the first or last element of the jp-grammar container; they only appear in the middle to group alternatives between two fixed parts (e.g. prefix + [ alt1 / alt2 ] + suffix)
            - If a jp-stack contains only ONE row, omit the brackets entirely (a single option needs no grouping)
            - NEVER use generic terms like "Phrase", "Clause", "Sentence", "Predicate" or "S" as pills; always use the specific conjugation form instead (V-る, V-た, V-て, V-ない, V-ば, V-たら, い-Adj, な-Adj, N, etc.)
            - Always make connectors explicit in the pill: if a な-Adj requires な (resp で) before the grammar pattern, write な-Adj+な (resp な-Adj+で) as a pill; if a noun requires の, write N+の; if a な-Adj or noun takes だ, write な-Adj+だ or N+だ

            EXAMPLES:

            Input: V-る + ほど
            Output:
            <div class="jp-grammar">
              <span class="jp-pill">V-る</span>
              <span class="jp-op">+</span>
              <span>ほど</span>
            </div>

            Input: V-る / V-ない / いA / N + ほど
            Output:
            <div class="jp-grammar">
              <div class="jp-stack">
                <div class="jp-row"><span class="jp-pill">V-る</span><span>/</span><span class="jp-pill">V-ない</span></div>
                <div class="jp-row"><span class="jp-pill">いA</span></div>
                <div class="jp-row"><span class="jp-pill">N</span></div>
              </div>
              <span class="jp-bracket-right jp-bracket-md" aria-hidden="true"></span>
              <span class="jp-op">+</span>
              <span>ほど</span>
            </div>

            Input: V-させる + て + もらう / くれる
            Output:
            <div class="jp-grammar">
              <span class="jp-pill">V-させる</span>
              <div class="jp-row"><span>て</span><span class="jp-op">+</span></div>
              <span class="jp-bracket-left jp-bracket-sm" aria-hidden="true"></span>
              <div class="jp-stack">
                <div>もらう</div>
                <div>くれる</div>
              </div>
            </div>

            Input: V-[ます] + ませんか  (ます is struck through inside the pill)
            Output:
            <div class="jp-grammar">
              <span class="jp-pill">V-<span class="jp-strike">ます</span></span>
              <span class="jp-op">+</span>
              <span>ませんか</span>
            </div>

            Input: N の / V-る / V-た / V-て いる + ようだ / ように / ような + N
            Output:
            <div class="jp-grammar">
              <div class="jp-stack">
                <div class="jp-row"><span class="jp-pill">N</span><span>の</span></div>
                <div class="jp-row"><span class="jp-pill">V-る</span><span>/</span><span class="jp-pill">V-た</span></div>
                <div class="jp-row"><span class="jp-pill">V-て</span><span>いる</span></div>
              </div>
              <span class="jp-bracket-right jp-bracket-md" aria-hidden="true"></span>
              <span class="jp-op">+</span>
              <span class="jp-bracket-left jp-bracket-md" aria-hidden="true"></span>
              <div class="jp-stack">
                <div>ようだ</div>
                <div>ように</div>
                <div class="jp-row"><span>ような</span><span class="jp-op">+</span><span class="jp-pill">N</span></div>
              </div>
            </div>
            """)
    @UserMessage("""
            Grammar title: {title}
            Construction: {construction}
            """)
    String generateDiagram(
            @V("title") String title,
            @V("construction") String construction
    );
}
