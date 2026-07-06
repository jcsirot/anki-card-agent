package org.chelonix.anki.library;

import java.util.List;
import java.util.Optional;

public interface LibraryTextStore {

    LibraryText create(String ownerId, NewLibraryText text);

    List<LibraryText> listByOwner(String ownerId);

    long countByOwner(String ownerId);

    Optional<LibraryText> getByOwnerAndId(String ownerId, String textId);

    boolean deleteByOwnerAndId(String ownerId, String textId);
}
