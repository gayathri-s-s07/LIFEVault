package com.lifevault.service;

import com.lifevault.entity.Document;
import com.lifevault.exception.FileStorageException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;

@Component
public class EncryptedFileStorage {

    private static final int NONCE_LENGTH = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final Path root;
    private final SecretKeySpec masterKey;
    private final String keyVersion;

    public EncryptedFileStorage(
            @Value("${lifevault.storage.root}") String rootDirectory,
            @Value("${lifevault.encryption.master-key}") String encodedMasterKey,
            @Value("${lifevault.encryption.key-version:v1}") String keyVersion
    ) {
        byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(encodedMasterKey);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("LIFEVAULT_ENCRYPTION_MASTER_KEY must be valid Base64.", exception);
        }
        if (keyBytes.length != 32) {
            throw new IllegalStateException("LIFEVAULT_ENCRYPTION_MASTER_KEY must decode to exactly 32 bytes.");
        }
        if (keyVersion.isBlank()) {
            throw new IllegalStateException("LIFEVAULT_ENCRYPTION_KEY_VERSION must not be blank.");
        }
        try {
            Path configuredRoot = Path.of(rootDirectory).toAbsolutePath().normalize();
            Files.createDirectories(configuredRoot);
            this.root = configuredRoot.toRealPath();
        } catch (IOException exception) {
            throw new IllegalStateException("The private document storage directory is unavailable.", exception);
        }
        this.masterKey = new SecretKeySpec(keyBytes, "AES");
        this.keyVersion = keyVersion;
        Arrays.fill(keyBytes, (byte) 0);
    }

    public StoredFile store(byte[] plaintext) {
        if (plaintext.length == 0) {
            throw new IllegalArgumentException("Cannot store an empty document.");
        }
        String storageKey = UUID.randomUUID() + ".lv";
        Path destination = resolveStoragePath(storageKey);
        byte[] dataKeyBytes = new byte[32];
        SECURE_RANDOM.nextBytes(dataKeyBytes);

        try {
            SecretKeySpec dataKey = new SecretKeySpec(dataKeyBytes, "AES");
            byte[] encryptedFile = encrypt(plaintext, dataKey, storageKey.getBytes(StandardCharsets.UTF_8));
            byte[] encryptedDataKey = encrypt(
                    dataKeyBytes,
                    masterKey,
                    keyVersion.getBytes(StandardCharsets.UTF_8)
            );
            Files.write(destination, encryptedFile, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            return new StoredFile(storageKey, encryptedDataKey, keyVersion);
        } catch (GeneralSecurityException | IOException exception) {
            try {
                Files.deleteIfExists(destination);
            } catch (IOException cleanupException) {
                exception.addSuppressed(cleanupException);
            }
            throw new FileStorageException("Unable to securely store the document.", exception);
        } finally {
            Arrays.fill(dataKeyBytes, (byte) 0);
        }
    }

    public byte[] read(Document document) {
        if (!keyVersion.equals(document.getEncryptionKeyVersion())) {
            throw new FileStorageException("The document encryption key version is unavailable.");
        }
        try {
            byte[] encryptedFile = Files.readAllBytes(resolveStoragePath(document.getStorageKey()));
            byte[] dataKeyBytes = decrypt(
                    document.getEncryptedDataKey(),
                    masterKey,
                    keyVersion.getBytes(StandardCharsets.UTF_8)
            );
            try {
                if (encryptedFile.length < NONCE_LENGTH + 16) {
                    throw new FileStorageException("The stored document is incomplete.");
                }
                byte[] nonce = Arrays.copyOfRange(encryptedFile, 0, NONCE_LENGTH);
                byte[] ciphertext = Arrays.copyOfRange(encryptedFile, NONCE_LENGTH, encryptedFile.length);
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(dataKeyBytes, "AES"),
                        new GCMParameterSpec(GCM_TAG_BITS, nonce));
                cipher.updateAAD(document.getStorageKey().getBytes(StandardCharsets.UTF_8));
                return cipher.doFinal(ciphertext);
            } finally {
                Arrays.fill(dataKeyBytes, (byte) 0);
            }
        } catch (IOException | GeneralSecurityException exception) {
            throw new FileStorageException("Unable to securely read the document.", exception);
        }
    }

    public void delete(String storageKey) {
        try {
            Files.deleteIfExists(resolveStoragePath(storageKey));
        } catch (IOException exception) {
            throw new FileStorageException("Unable to remove the private document file.", exception);
        }
    }

    private byte[] encrypt(byte[] plaintext, SecretKeySpec key, byte[] associatedData)
            throws GeneralSecurityException {
        byte[] nonce = new byte[NONCE_LENGTH];
        SECURE_RANDOM.nextBytes(nonce);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, nonce));
        cipher.updateAAD(associatedData);
        byte[] ciphertext = cipher.doFinal(plaintext);
        return ByteBuffer.allocate(nonce.length + ciphertext.length).put(nonce).put(ciphertext).array();
    }

    private byte[] decrypt(byte[] encrypted, SecretKeySpec key, byte[] associatedData)
            throws GeneralSecurityException {
        if (encrypted.length < NONCE_LENGTH + 16) {
            throw new FileStorageException("The encrypted document key is incomplete.");
        }
        byte[] nonce = Arrays.copyOfRange(encrypted, 0, NONCE_LENGTH);
        byte[] ciphertext = Arrays.copyOfRange(encrypted, NONCE_LENGTH, encrypted.length);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, nonce));
        cipher.updateAAD(associatedData);
        return cipher.doFinal(ciphertext);
    }

    private Path resolveStoragePath(String storageKey) {
        if (storageKey == null || !storageKey.matches("[0-9a-fA-F-]{36}\\.lv")) {
            throw new FileStorageException("The stored document reference is invalid.");
        }
        Path resolved = root.resolve(storageKey).normalize();
        if (!resolved.startsWith(root)) {
            throw new FileStorageException("The stored document reference is invalid.");
        }
        return resolved;
    }

    public record StoredFile(String storageKey, byte[] encryptedDataKey, String encryptionKeyVersion) {
        public StoredFile {
            encryptedDataKey = encryptedDataKey.clone();
        }

        @Override
        public byte[] encryptedDataKey() {
            return encryptedDataKey.clone();
        }
    }
}
