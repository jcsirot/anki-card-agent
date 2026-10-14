package org.chelonix.anki.mokuro;

public class MokuroNotFoundException extends RuntimeException {

    public MokuroNotFoundException() {
        super("Volume ou fichier Mokuro introuvable.");
    }
}
