package com.lifevault.service;

import com.lifevault.entity.Document;
import com.lifevault.exception.FileStorageException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EncryptedFileStorageTest {

    @TempDir
    Path storageDirectory;

    private EncryptedFileStorage fileStorage;

    @BeforeEach
    void setUp() {
        String masterKey = Base64.getEncoder().encodeToString(new byte[32]);
        fileStorage = new EncryptedFileStorage(storageDirectory.toString(), masterKey, "test-v1");
    }

    @Test
    void encryptedFileCanBeReadBackWithoutWritingPlaintextToDisk() throws Exception {
        byte[] plaintext = "private document contents".getBytes();
        EncryptedFileStorage.StoredFile stored = fileStorage.store(plaintext);
        Document document = document(stored);

        assertArrayEquals(plaintext, fileStorage.read(document));
        assertFalse(Arrays.equals(plaintext, Files.readAllBytes(storageDirectory.resolve(stored.storageKey()))));
    }

    @Test
    void authenticatedEncryptionRejectsTamperedFileContents() throws Exception {
        byte[] plaintext = "private document contents".getBytes();
        EncryptedFileStorage.StoredFile stored = fileStorage.store(plaintext);
        Document document = document(stored);
        Path storedPath = storageDirectory.resolve(stored.storageKey());
        byte[] ciphertext = Files.readAllBytes(storedPath);
        ciphertext[ciphertext.length - 1] ^= 1;
        Files.write(storedPath, ciphertext);

        assertThrows(FileStorageException.class, () -> fileStorage.read(document));
    }

    @Test
    void refusesPathTraversalAndUnknownKeyVersions() {
        Document traversal = new Document(
                "document-id", "owner-id", "name", "name.pdf", "../private.lv",
                new byte[60], "test-v1", "application/pdf", "pdf", 1, "0".repeat(64)
        );
        Document wrongKeyVersion = new Document(
                "document-id", "owner-id", "name", "name.pdf", "00000000-0000-0000-0000-000000000000.lv",
                new byte[60], "unknown-version", "application/pdf", "pdf", 1, "0".repeat(64)
        );

        assertThrows(FileStorageException.class, () -> fileStorage.read(traversal));
        assertThrows(FileStorageException.class, () -> fileStorage.read(wrongKeyVersion));
    }

    private static Document document(EncryptedFileStorage.StoredFile stored) {
        return new Document(
                "document-id",
                "owner-id",
                "name",
                "name.pdf",
                stored.storageKey(),
                stored.encryptedDataKey(),
                stored.encryptionKeyVersion(),
                "application/pdf",
                "pdf",
                1,
                "0".repeat(64)
        );
    }
}
