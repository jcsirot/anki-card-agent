package org.chelonix.anki.library;

import java.util.List;

public record NewLibraryText(
        String title,
        List<String> tags,
        String content,
        String contentType
) {}
