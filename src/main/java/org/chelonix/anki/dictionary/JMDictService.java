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
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class JMDictService {

    private Map<String, List<DictionaryEntry>> wordIndex    = Collections.emptyMap();
    private Map<String, List<DictionaryEntry>> readingIndex = Collections.emptyMap();

    void onStart(@Observes StartupEvent event) {
        long t0 = System.currentTimeMillis();
        Map<String, List<DictionaryEntry>> words    = new HashMap<>();
        Map<String, List<DictionaryEntry>> readings = new HashMap<>();

        try (var stream = getClass().getResourceAsStream("/jmdict.csv");
             var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {

            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;
                String[] cols = line.split("\\|", -1);
                if (cols.length < 3) continue;

                String word               = cols[0].trim();
                List<String> entryReadings     = splitSemicolon(cols[1]);
                List<String> translations = splitSemicolon(cols[2]);

                DictionaryEntry entry = new DictionaryEntry(word, entryReadings, translations);

                words.computeIfAbsent(word, k -> new ArrayList<>()).add(entry);

                for (String reading : entryReadings) {
                    readings.computeIfAbsent(reading, k -> new ArrayList<>()).add(entry);
                }
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to load JMDict dictionary", e);
        }

        wordIndex    = Collections.unmodifiableMap(words);
        readingIndex = Collections.unmodifiableMap(readings);
        Log.infof("JMDict loaded: %d words, %d readings in %d ms",
                wordIndex.size(), readingIndex.size(), System.currentTimeMillis() - t0);
    }

    /**
     * Looks up entries by word first. If nothing is found and a reading is provided,
     * falls back to the reading index filtered to entries that contain that reading.
     */
    public List<DictionaryEntry> lookup(String word, String reading) {
        List<DictionaryEntry> byWord = wordIndex.getOrDefault(word, Collections.emptyList());
        if (!byWord.isEmpty()) return byWord;

        if (reading == null || reading.isBlank()) return Collections.emptyList();

        return readingIndex.getOrDefault(reading, Collections.emptyList());
    }

    private static List<String> splitSemicolon(String value) {
        return Arrays.stream(value.split(";"))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .toList();
    }
}
