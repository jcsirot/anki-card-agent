package org.chelonix.anki.dictionary;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.StringReader;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JMDictServiceTest {

    @Test
    void lookupByVariantWord_returnsPrimaryWordAndAlternates() throws Exception {
        JMDictService service = serviceFor("""
                持ち直す|もちなおす|to recover|1315670
                持直す|もちなおす|to recover|1315670
                持ちなおす|もちなおす|to recover|1315670
                別語|べつご|other word|2390280
                """);

        List<DictionaryEntry> entries = service.lookup("持直す", null);
        assertEquals(1, entries.size());

        DictionaryEntry entry = entries.getFirst();
        assertEquals("持ち直す", entry.word());
        assertEquals(List.of("持直す", "持ちなおす"), entry.alternateWords());
        assertEquals(List.of("もちなおす"), entry.readings());
        assertEquals(List.of("to recover"), entry.translations());
    }

  @Test
  void lookupByReadings_returnsPrimaryWordAndAlternates() throws Exception {
    JMDictService service = serviceFor("""
                持ち直す|もちなおす|to recover|1315670
                持直す|もちなおす|to recover|1315670
                持ちなおす|もちなおす|to recover|1315670
                別語|べつご|other word|2390280
                """);

    List<DictionaryEntry> entries = service.lookup("もちなおす", null);
    assertEquals(1, entries.size());

    DictionaryEntry entry = entries.getFirst();
    assertEquals("持ち直す", entry.word());
    assertEquals(List.of("持直す", "持ちなおす"), entry.alternateWords());
    assertEquals(List.of("もちなおす"), entry.readings());
    assertEquals(List.of("to recover"), entry.translations());
  }

  @Test
    void lookupFallbackByReading_keepsPrimaryWordAndAlternates() throws Exception {
        JMDictService service = serviceFor("""
                年の瀬|としのせ|year end|1468130
                歳の瀬|としのせ|year end|1468130
                """);

        List<DictionaryEntry> entries = service.lookup("unknown", "としのせ");
        assertEquals(1, entries.size());

        DictionaryEntry entry = entries.getFirst();
        assertEquals("年の瀬", entry.word());
        assertEquals(List.of("歳の瀬"), entry.alternateWords());
    }

    @Test
    void lookupByReadingTermWithoutFallbackParameter_matchesReadingIndex() throws Exception {
        JMDictService service = serviceFor("""
                初鴬|はつうぐいす|first bush warbler|2624650
                初鶯|はつうぐいす|first bush warbler|2624650
                """);

        List<DictionaryEntry> entries = service.lookup("はつうぐいす", null);
        assertEquals(1, entries.size());
        assertTrue(entries.getFirst().alternateWords().contains("初鶯"));
    }

    private static JMDictService serviceFor(String csvContent) throws Exception {
        JMDictService service = new JMDictService();
        service.loadFromReader(new BufferedReader(new StringReader(csvContent)));
        return service;
    }
}
