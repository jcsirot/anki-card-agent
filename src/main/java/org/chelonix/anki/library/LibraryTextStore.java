package org.chelonix.anki.library;

import java.util.List;

public interface LibraryTextStore {

    LibraryText create(String ownerId, NewLibraryText text);

    List<LibraryText> listByOwner(String ownerId);

    long countByOwner(String ownerId);

    boolean deleteByOwnerAndId(String ownerId, String textId);
}
