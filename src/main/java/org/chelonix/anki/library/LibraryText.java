package org.chelonix.anki.library;

import java.time.Instant;
import java.util.List;

public record LibraryText(
        String id,
        String title,
        List<String> tags,
        String content,
        String contentType,
        Instant createdAt
) {}
