package org.chelonix.anki.mokuro;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class MokuroVolumeSupport {

    static final int MAX_FILES_PER_VOLUME = 10_000;
    static final int MAX_PATH_LENGTH = 512;
    static final long MAX_MOKURO_FILE_BYTES = 20L * 1024 * 1024;

    record UploadManifest(String mokuroPath, List<MokuroVolumeStore.FileDescriptor> files, long totalBytes) {}

    record ParsedDocument(
            String title,
            String volume,
            int pageCount,
            String titleUuid,
            String volumeUuid,
            List<List<String>> imageCandidates
    ) {}

    private MokuroVolumeSupport() {}

    static String sha256Hex(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 n’est pas disponible.", e);
        }
    }

    static UploadManifest validateManifest(String mokuroPath, List<MokuroVolumeStore.FileDescriptor> files) {
        String normalizedMokuroPath = normalizeObjectPath(mokuroPath);
        if (!normalizedMokuroPath.toLowerCase(Locale.ROOT).endsWith(".mokuro")) {
            throw new IllegalArgumentException("Le fichier Mokuro doit avoir l’extension .mokuro.");
        }
        if (files == null || files.isEmpty() || files.size() > MAX_FILES_PER_VOLUME) {
            throw new IllegalArgumentException("Le volume ne contient aucun fichier ou trop de fichiers.");
        }

        List<MokuroVolumeStore.FileDescriptor> normalizedFiles = new ArrayList<>(files.size());
        Set<String> paths = new LinkedHashSet<>();
        long totalBytes = 0;
        long manifestBytes = 0;
        int mokuroCount = 0;
        for (MokuroVolumeStore.FileDescriptor file : files) {
            if (file == null || file.sizeBytes() <= 0) {
                throw new IllegalArgumentException("La liste des fichiers du volume est invalide.");
            }
            String path = normalizeObjectPath(file.path());
            if (!paths.add(path)) {
                throw new IllegalArgumentException("Le volume contient un chemin de fichier en double.");
            }
            if (file.sizeBytes() > Long.MAX_VALUE - totalBytes) {
                throw new IllegalArgumentException("La taille totale du volume est invalide.");
            }
            totalBytes += file.sizeBytes();
            manifestBytes += path.getBytes(StandardCharsets.UTF_8).length + 24L;
            if (manifestBytes > 500_000) {
                throw new IllegalArgumentException("La liste des fichiers du volume est trop volumineuse.");
            }
            if (path.toLowerCase(Locale.ROOT).endsWith(".mokuro")) {
                mokuroCount++;
                if (!path.equals(normalizedMokuroPath) || file.sizeBytes() > MAX_MOKURO_FILE_BYTES) {
                    throw new IllegalArgumentException("Le volume doit contenir un seul fichier .mokuro valide.");
                }
            }
            normalizedFiles.add(new MokuroVolumeStore.FileDescriptor(path, file.sizeBytes()));
        }
        if (mokuroCount != 1 || !paths.contains(normalizedMokuroPath) || totalBytes == 0) {
            throw new IllegalArgumentException("Le volume doit contenir son fichier .mokuro et ses images.");
        }
        return new UploadManifest(normalizedMokuroPath, List.copyOf(normalizedFiles), totalBytes);
    }

    static ParsedDocument parseMokuro(ObjectMapper mapper, byte[] raw, String mokuroPath) {
        if (raw == null || raw.length == 0 || raw.length > MAX_MOKURO_FILE_BYTES) {
            throw new IllegalArgumentException("Le fichier .mokuro est vide ou dépasse la taille maximale.");
        }
        JsonNode root;
        try {
            root = mapper.readTree(new String(raw, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalArgumentException("Le fichier .mokuro n’est pas un JSON valide.", e);
        }
        JsonNode pagesNode = root == null ? null : root.get("pages");
        if (pagesNode == null || !pagesNode.isArray() || pagesNode.isEmpty()) {
            throw new IllegalArgumentException("Le fichier .mokuro ne contient aucune page.");
        }

        String volume = text(root, "volume");
        String title = text(root, "title");
        if (title.isBlank()) {
            String name = mokuroPath.substring(mokuroPath.lastIndexOf('/') + 1);
            title = name.replaceFirst("(?i)\\.mokuro$", "");
        }

        List<List<String>> imageCandidates = new ArrayList<>(pagesNode.size());
        for (JsonNode page : pagesNode) {
            if (!page.isObject()) {
                throw new IllegalArgumentException("Le fichier .mokuro contient une page invalide.");
            }
            String imagePath = text(page, "img_path");
            if (imagePath.isBlank()) {
                throw new IllegalArgumentException("Le fichier .mokuro contient une page sans image.");
            }
            List<String> candidates = imagePathCandidates(mokuroPath, volume, imagePath);
            if (candidates.isEmpty()) {
                throw new IllegalArgumentException("Le fichier .mokuro contient un chemin d’image invalide.");
            }
            imageCandidates.add(candidates);
        }
        return new ParsedDocument(
                title,
                volume,
                pagesNode.size(),
                text(root, "title_uuid"),
                text(root, "volume_uuid"),
                List.copyOf(imageCandidates)
        );
    }

    static List<String> imagePathCandidates(String mokuroPath, String volumeName, String imagePath) {
        String normalizedMokuroPath = normalizeObjectPath(mokuroPath);
        String mokuroDirectory = parentPath(normalizedMokuroPath);
        String mokuroStem = normalizedMokuroPath.substring(normalizedMokuroPath.lastIndexOf('/') + 1)
                .replaceFirst("(?i)\\.mokuro$", "");
        String normalizedVolume = normalizeRelativePath(volumeName);
        List<String> candidates = new ArrayList<>();
        addCandidate(candidates, resolveRelativePath("", imagePath));
        addCandidate(candidates, resolveRelativePath(mokuroDirectory, imagePath));
        addCandidate(candidates, resolveRelativePath(normalizedVolume, imagePath));
        addCandidate(candidates, resolveRelativePath(mokuroDirectory, join(normalizedVolume, imagePath)));
        addCandidate(candidates, resolveRelativePath(mokuroDirectory, join(mokuroStem, imagePath)));
        return List.copyOf(new LinkedHashSet<>(candidates));
    }

    static String normalizeObjectPath(String path) {
        String normalized = normalizeRelativePath(path);
        if (normalized.isBlank() || normalized.length() > MAX_PATH_LENGTH) {
            throw new IllegalArgumentException("Le chemin d’un fichier du volume est invalide.");
        }
        return normalized;
    }

    static String normalizeRelativePath(String path) {
        if (path == null) return "";
        String normalized = path.replace('\\', '/').trim();
        if (normalized.startsWith("/") || normalized.matches("^[a-zA-Z]:/.*")) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        for (String part : normalized.split("/")) {
            if (part.isBlank() || part.equals(".")) continue;
            if (part.equals("..")) return "";
            parts.add(part);
        }
        return String.join("/", parts);
    }

    static String resolveRequestedPath(String path) {
        return normalizeObjectPath(path);
    }

    private static String resolveRelativePath(String base, String relative) {
        if (relative == null) return "";
        String normalized = relative.replace('\\', '/').trim();
        if (normalized.startsWith("/") || normalized.matches("^[a-zA-Z]:/.*")) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        String normalizedBase = normalizeRelativePath(base);
        if (!normalizedBase.isBlank()) {
            parts.addAll(List.of(normalizedBase.split("/")));
        }
        for (String part : normalized.split("/")) {
            if (part.isBlank() || part.equals(".")) continue;
            if (part.equals("..")) {
                if (parts.isEmpty()) return "";
                parts.remove(parts.size() - 1);
            } else {
                parts.add(part);
            }
        }
        return String.join("/", parts);
    }

    private static void addCandidate(List<String> candidates, String candidate) {
        if (candidate != null && !candidate.isBlank() && !candidates.contains(candidate)) {
            candidates.add(candidate);
        }
    }

    private static String parentPath(String path) {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? "" : path.substring(0, slash);
    }

    private static String join(String base, String relative) {
        if (base == null || base.isBlank()) return relative == null ? "" : relative;
        if (relative == null || relative.isBlank()) return base;
        return base + "/" + relative;
    }

    private static String text(JsonNode node, String fieldName) {
        JsonNode value = node == null ? null : node.get(fieldName);
        return value != null && value.isTextual() ? value.asText().trim() : "";
    }
}
