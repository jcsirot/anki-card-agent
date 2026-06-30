package org.chelonix.anki.reader;

import jakarta.enterprise.context.ApplicationScoped;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@ApplicationScoped
public class TextStore {

    private final ConcurrentHashMap<String, String> store = new ConcurrentHashMap<>();

    public String save(String text) {
        String id = UUID.randomUUID().toString();
        store.put(id, text);
        return id;
    }

    public Optional<String> get(String id) {
        return Optional.ofNullable(store.get(id));
    }
}
