package org.chelonix.anki.dictionary;

import io.quarkus.logging.Log;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@ApplicationScoped
public class JMDictService {

    private Map<String, List<DictionaryEntry>> wordIndex    = Collections.emptyMap();
    private Map<String, List<DictionaryEntry>> readingIndex = Collections.emptyMap();

    void onStart(@Observes StartupEvent event) {
        long t0 = System.currentTimeMillis();

        try (var stream = getClass().getResourceAsStream("/jmdict.csv");
             var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            loadFromReader(reader);
        } catch (Exception e) {
            throw new RuntimeException("Failed to load JMDict dictionary", e);
        }

        Log.infof("JMDict loaded: %d words, %d readings in %d ms",
                wordIndex.size(), readingIndex.size(), System.currentTimeMillis() - t0);
    }

    void loadFromReader(BufferedReader reader) throws Exception {
        Map<String, EntryAccumulator> groupedEntries = new LinkedHashMap<>();
        String line;
        int lineNumber = 0;

        while ((line = reader.readLine()) != null) {
            lineNumber++;
            if (line.isBlank()) {
                continue;
            }
            String[] cols = line.split("\\|", -1);
            if (cols.length < 3) {
                continue;
            }

            String word = cols[0].trim();
            if (word.isBlank()) {
                continue;
            }

            List<String> entryReadings = splitSemicolon(cols[1]);
            List<String> translations = splitSemicolon(cols[2]);
            String key = entryKey(cols, lineNumber);

            EntryAccumulator accumulator = groupedEntries.computeIfAbsent(key, ignored -> new EntryAccumulator());
            accumulator.addWord(word);
            accumulator.addReadings(entryReadings);
            accumulator.addTranslations(translations);
        }

        Map<String, List<DictionaryEntry>> words = new HashMap<>();
        Map<String, List<DictionaryEntry>> readings = new HashMap<>();
        for (EntryAccumulator accumulator : groupedEntries.values()) {
            DictionaryEntry entry = accumulator.toEntry();
            if (entry == null) {
                continue;
            }
            index(words, entry.word(), entry);
            for (String alternateWord : entry.alternateWords()) {
                index(words, alternateWord, entry);
            }
            for (String reading : entry.readings()) {
                index(readings, reading, entry);
            }
        }

        wordIndex = Collections.unmodifiableMap(words);
        readingIndex = Collections.unmodifiableMap(readings);
    }

    /**
     * Looks up entries by word first. If nothing is found and a reading is provided,
     * falls back to the reading index filtered to entries that contain that reading.
     */
    public List<DictionaryEntry> lookup(String word, String reading) {
        List<DictionaryEntry> byTerm = wordIndex.getOrDefault(word, Collections.emptyList());
        if (!byTerm.isEmpty()) {
            return byTerm;
        }
        byTerm = readingIndex.getOrDefault(word, Collections.emptyList());
        if (!byTerm.isEmpty()) {
            return byTerm;
        }

        if (reading == null || reading.isBlank()) return Collections.emptyList();

        return readingIndex.getOrDefault(reading, Collections.emptyList());
    }

    private static String entryKey(String[] cols, int lineNumber) {
        if (cols.length >= 4) {
            String sequence = cols[3].trim();
            if (!sequence.isBlank()) {
                return "seq:" + sequence;
            }
        }
        return "line:" + lineNumber;
    }

    private static void index(Map<String, List<DictionaryEntry>> index, String key, DictionaryEntry entry) {
        if (key == null || key.isBlank()) {
            return;
        }
        index.computeIfAbsent(key, ignored -> new ArrayList<>()).add(entry);
    }

    private static List<String> splitSemicolon(String value) {
        return Arrays.stream(value.split(";"))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .toList();
    }

    private static final class EntryAccumulator {
        private String mainWord;
        private final Set<String> alternateWords = new LinkedHashSet<>();
        private final Set<String> readings = new LinkedHashSet<>();
        private final Set<String> translations = new LinkedHashSet<>();

        void addWord(String word) {
            if (mainWord == null) {
                mainWord = word;
                return;
            }
            if (!mainWord.equals(word)) {
                alternateWords.add(word);
            }
        }

        void addReadings(List<String> values) {
            readings.addAll(values);
        }

        void addTranslations(List<String> values) {
            translations.addAll(values);
        }

        DictionaryEntry toEntry() {
            if (mainWord == null || mainWord.isBlank()) {
                return null;
            }
            return new DictionaryEntry(
                    mainWord,
                    List.copyOf(alternateWords),
                    List.copyOf(readings),
                    List.copyOf(translations)
            );
        }
    }
}
