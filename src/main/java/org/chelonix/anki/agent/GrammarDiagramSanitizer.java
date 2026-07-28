package org.chelonix.anki.agent;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Validates the HTML fragment produced by {@link GrammarDiagramAiService} before it is stored on a
 * card or injected into the page.
 * <p>
 * The output of this service is rendered twice with {@code innerHTML} — once in the browser by
 * {@code app.js}, once inside Anki — and it is derived from user-supplied text (the grammar point).
 * The prompt asks the model to restrict itself to the jp-* component system, but a prompt is not an
 * enforcement mechanism, so the fragment is re-checked here against an allowlist of tags, attributes
 * and classes. Anything outside that allowlist rejects the whole fragment; callers then fall back to
 * the plain-text construction.
 * <p>
 * Validation is deliberately all-or-nothing: nothing is rewritten or stripped, because a partially
 * repaired diagram is more misleading to a learner than no diagram at all.
 */
public final class GrammarDiagramSanitizer {

    private GrammarDiagramSanitizer() {}

    private static final Set<String> ALLOWED_TAGS = Set.of("div", "span");

    private static final Set<String> ALLOWED_ATTRIBUTES = Set.of("class", "aria-hidden");

    private static final Set<String> ALLOWED_CLASSES = Set.of(
            "jp-grammar",
            "jp-row", "jp-inline",
            "jp-stack", "jp-stack-compact",
            "jp-pill", "jp-op", "jp-strike",
            "jp-bracket-left", "jp-bracket-right",
            "jp-bracket-xs", "jp-bracket-sm", "jp-bracket-md", "jp-bracket-lg");

    private static final String ROOT_TAG   = "div";
    private static final String ROOT_CLASS = "jp-grammar";

    /** Group 1: leading "/" for a closing tag, 2: tag name, 3: raw attributes, 4: trailing "/". */
    private static final Pattern TAG = Pattern.compile("<(/?)([a-zA-Z][a-zA-Z0-9]*)([^>]*?)(/?)>");

    /** A single double-quoted attribute. Anything not matching this shape invalidates the fragment. */
    private static final Pattern ATTRIBUTE = Pattern.compile("\\s+([a-zA-Z][a-zA-Z0-9-]*)\\s*=\\s*\"([^\"]*)\"");

    /** Generous ceiling for a diagram; guards against a runaway generation. */
    private static final int MAX_LENGTH = 8_000;

    /**
     * Strips the markdown code fences the model sometimes emits and validates the result.
     *
     * @return the fragment when it is a valid jp-grammar diagram, an empty string otherwise
     */
    public static String sanitize(String raw) {
        if (raw == null || raw.isBlank()) return "";
        String fragment = stripCodeFence(raw.strip());
        if (fragment.isEmpty() || fragment.length() > MAX_LENGTH) return "";
        return isValid(fragment) ? fragment : "";
    }

    private static String stripCodeFence(String s) {
        if (!s.startsWith("```")) return s;
        return s.replaceFirst("^```[a-zA-Z]*\\n?", "").replaceFirst("(?s)```\\s*$", "").strip();
    }

    /**
     * Walks the fragment tag by tag, checking that every tag, attribute and class is allowed, that
     * tags are balanced, and that the whole fragment is a single {@code <div class="jp-grammar">}
     * element with no content around it.
     */
    private static boolean isValid(String fragment) {
        Deque<String> openTags = new ArrayDeque<>();
        Matcher tag = TAG.matcher(fragment);
        int cursor = 0;
        boolean rootOpened = false;
        boolean rootClosed = false;

        while (tag.find()) {
            String between = fragment.substring(cursor, tag.start());
            // A '<' outside a well-formed tag means a comment, a doctype or a malformed element.
            if (between.indexOf('<') >= 0) return false;
            // Text is only allowed inside the root element.
            if (openTags.isEmpty() && !between.isBlank()) return false;
            if (rootClosed) return false;

            String name = tag.group(2).toLowerCase(Locale.ROOT);
            if (!ALLOWED_TAGS.contains(name)) return false;

            if ("/".equals(tag.group(1))) {
                if (!tag.group(3).isBlank()) return false;
                if (openTags.isEmpty() || !openTags.pop().equals(name)) return false;
                if (openTags.isEmpty()) rootClosed = true;
            } else {
                if (rootOpened && openTags.isEmpty()) return false;  // a second root element
                Set<String> classes = allowedClassesOf(tag.group(3));
                if (classes == null) return false;
                if (!rootOpened) {
                    if (!name.equals(ROOT_TAG) || !classes.contains(ROOT_CLASS)) return false;
                    rootOpened = true;
                }
                if (!"/".equals(tag.group(4))) openTags.push(name);
            }
            cursor = tag.end();
        }

        String trailing = fragment.substring(cursor);
        if (trailing.indexOf('<') >= 0 || !trailing.isBlank()) return false;
        return rootOpened && openTags.isEmpty();
    }

    /**
     * Validates the raw attribute string of an opening tag.
     *
     * @return the CSS classes it declares, or {@code null} if any attribute, value or class is not allowed
     */
    private static Set<String> allowedClassesOf(String rawAttributes) {
        if (rawAttributes.isBlank()) return Set.of();

        Set<String> classes = new HashSet<>();
        Matcher attribute = ATTRIBUTE.matcher(rawAttributes);
        int cursor = 0;

        while (attribute.find()) {
            // Reject anything between two attributes: an unquoted value such as onclick=alert(1)
            // would otherwise be skipped over silently.
            if (attribute.start() != cursor) return null;

            String name  = attribute.group(1).toLowerCase(Locale.ROOT);
            String value = attribute.group(2);
            if (!ALLOWED_ATTRIBUTES.contains(name)) return null;

            if (name.equals("class")) {
                for (String cssClass : value.trim().split("\\s+")) {
                    if (cssClass.isEmpty()) continue;
                    if (!ALLOWED_CLASSES.contains(cssClass)) return null;
                    classes.add(cssClass);
                }
            } else if (!value.equals("true") && !value.equals("false")) {
                return null;  // aria-hidden
            }
            cursor = attribute.end();
        }

        return rawAttributes.substring(cursor).isBlank() ? classes : null;
    }
}
