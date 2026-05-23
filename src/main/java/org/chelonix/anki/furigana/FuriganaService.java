package org.chelonix.anki.furigana;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Resolves the active {@link FuriganaAnnotator} based on the
 * {@code anki.furigana.provider} configuration property.
 *
 * <p>Inject this bean wherever furigana generation is needed;
 * adding a new provider only requires implementing {@link FuriganaAnnotator}
 * and registering its {@code providerId()}.
 */
@ApplicationScoped
public class FuriganaService {

    @ConfigProperty(name = "anki.furigana.provider", defaultValue = "kuromoji")
    String provider;

    @Inject
    @Any
    Instance<FuriganaAnnotator> annotators;

    /**
     * Delegates to the configured provider.
     *
     * @throws IllegalStateException if no annotator matches the configured provider id
     */
    public String annotate(String sentence) {
        for (FuriganaAnnotator annotator : annotators) {
            if (annotator.providerId().equals(provider)) {
                return annotator.annotate(sentence);
            }
        }
        throw new IllegalStateException(
                "No FuriganaAnnotator found for provider '" + provider + "'. " +
                "Check the anki.furigana.provider property."
        );
    }
}
