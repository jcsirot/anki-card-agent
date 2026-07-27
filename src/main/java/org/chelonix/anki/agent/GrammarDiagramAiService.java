package org.chelonix.anki.agent;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.quarkiverse.langchain4j.RegisterAiService;

/**
 * AI service that generates an HTML diagram fragment for a Japanese grammar construction pattern.
 * The output uses the jp-* CSS component system defined in anki-templates/style.css and is validated
 * by {@link GrammarDiagramSanitizer} before it reaches a card or the browser.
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
            <div class="jp-stack">                         — vertical stack of alternatives
            <div class="jp-stack jp-stack-compact">        — same, with tighter gaps; use when the stack has 4 rows or more
            <span class="jp-pill">TEXT</span>              — a grammar token as a highlighted pill
                                                             (e.g. V-る, V-ない, V-て, V-た, V-させる, N, いA, なA)
            <span class="jp-op">TEXT</span>                — an operator: + / or
            <span class="jp-bracket-left  jp-bracket-SIZE" aria-hidden="true"></span>  — left bracket [
            <span class="jp-bracket-right jp-bracket-SIZE" aria-hidden="true"></span>  — right bracket ]
              SIZE: jp-bracket-sm (2 rows), jp-bracket-md (3 rows), jp-bracket-lg (4+ rows)
            <span class="jp-strike">TEXT</span>            — strikethrough (for forms that are removed/replaced)

            STRUCTURE RULES:
            - Root element MUST be <div class="jp-grammar">
            - The only tags allowed anywhere are <div> and <span>, and the only attributes allowed are
              class and aria-hidden. No inline styles, no other attributes, no comments, no other CSS class.
            - Use jp-pill for ALL grammar token labels (verb forms, POS abbreviations, conjugation patterns)
            - Plain Japanese grammar words (ほど, ように, かわりに, て, etc.) are plain <span> without class
            - EVERY row inside a jp-stack MUST be a <div class="jp-row">, never a bare <div>
            - ALL operators (+ and /) MUST be wrapped in <span class="jp-op">, including the / that
              separates two alternatives on the same row

            BRACKET RULES:
            - Brackets group the alternatives of a jp-stack, and only ever appear next to a jp-stack.
            - If a jp-stack contains only ONE row, omit the brackets entirely — a single option needs no grouping.
            - Which bracket(s) a stack takes depends on its position in the diagram:
                * stack at the START of the diagram → closing jp-bracket-right AFTER it only
                * stack at the END of the diagram   → opening jp-bracket-left BEFORE it only
                * stack in the MIDDLE               → jp-bracket-left before it AND jp-bracket-right after it
              A bracket must therefore never be the very first or the very last element of jp-grammar.
            - Choose the SIZE by counting the rows of the stack it belongs to: 2→sm, 3→md, 4+→lg

            TOKEN RULES:
            """ + GrammarNotation.TOKEN_RULES + """
            - The masu stem is written as a pill containing a struck-through ます:
              <span class="jp-pill">V-<span class="jp-strike">ます</span></span>

            The "Grammar title" you receive is context to disambiguate the pattern; it is never rendered
            in the output. Diagram only the "Construction" line.

            If a construction cannot be expressed with the components above, fall back to the simplest
            valid diagram — a single jp-row of pills, plain spans and jp-op operators. Never invent a class.

            EXAMPLES:

            Grammar title: 〜ほど
            Construction: V-る + ほど
            Output:
            <div class="jp-grammar">
              <span class="jp-pill">V-る</span>
              <span class="jp-op">+</span>
              <span>ほど</span>
            </div>

            Grammar title: 〜ほど
            Construction: V-る / V-ない / いA / N + ほど
            Output:
            <div class="jp-grammar">
              <div class="jp-stack">
                <div class="jp-row"><span class="jp-pill">V-る</span><span class="jp-op">/</span><span class="jp-pill">V-ない</span></div>
                <div class="jp-row"><span class="jp-pill">いA</span></div>
                <div class="jp-row"><span class="jp-pill">N</span></div>
              </div>
              <span class="jp-bracket-right jp-bracket-md" aria-hidden="true"></span>
              <span class="jp-op">+</span>
              <span>ほど</span>
            </div>

            Grammar title: 〜させてもらう
            Construction: V-させる + て + もらう / くれる
            Output:
            <div class="jp-grammar">
              <span class="jp-pill">V-させる</span>
              <div class="jp-row"><span>て</span><span class="jp-op">+</span></div>
              <span class="jp-bracket-left jp-bracket-sm" aria-hidden="true"></span>
              <div class="jp-stack">
                <div class="jp-row"><span>もらう</span></div>
                <div class="jp-row"><span>くれる</span></div>
              </div>
            </div>

            Grammar title: 〜ませんか
            Construction: V-ます + ませんか
            Output:
            <div class="jp-grammar">
              <span class="jp-pill">V-<span class="jp-strike">ます</span></span>
              <span class="jp-op">+</span>
              <span>ませんか</span>
            </div>

            Grammar title: 〜ようだ
            Construction: N の / V-る / V-た / V-て いる + ようだ / ように / ような + N
            Output:
            <div class="jp-grammar">
              <div class="jp-stack">
                <div class="jp-row"><span class="jp-pill">N</span><span>の</span></div>
                <div class="jp-row"><span class="jp-pill">V-る</span><span class="jp-op">/</span><span class="jp-pill">V-た</span></div>
                <div class="jp-row"><span class="jp-pill">V-て</span><span>いる</span></div>
              </div>
              <span class="jp-bracket-right jp-bracket-md" aria-hidden="true"></span>
              <span class="jp-op">+</span>
              <span class="jp-bracket-left jp-bracket-md" aria-hidden="true"></span>
              <div class="jp-stack">
                <div class="jp-row"><span>ようだ</span></div>
                <div class="jp-row"><span>ように</span></div>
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
