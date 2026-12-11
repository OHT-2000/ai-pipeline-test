package com.marketplace.platform;

import java.nio.file.Files;
import java.nio.file.Path;

/** Locates repository-level files (contracts, catalogues) when tests run from the backend module. */
final class RepositoryFiles {

    private RepositoryFiles() {
    }

    static Path resolve(String relativePath) {
        Path current = Path.of("").toAbsolutePath();
        for (int depth = 0; depth < 6 && current != null; depth++) {
            Path candidate = current.resolve(relativePath);
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repository file: " + relativePath);
    }
}
