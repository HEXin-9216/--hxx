package com.example.enterprisedocumentstorageandsharingplatform.service;

import com.example.enterprisedocumentstorageandsharingplatform.util.FileEncryptionUtils;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;

@Service
public class EncryptionService {

    @Value("${app.encryption.enabled:false}")
    private boolean encryptionEnabled;

    @Value("${app.encryption.password:}")
    private String encryptionPassword;

    private char[] cachedPassword;

    @PostConstruct
    public void init() {
        if (!encryptionEnabled) {
            cachedPassword = null;
            return;
        }
        if (encryptionPassword == null || encryptionPassword.isBlank()) {
            throw new IllegalStateException("文件加密已开启，但未配置 app.encryption.password");
        }
        cachedPassword = encryptionPassword.toCharArray();
    }

    public byte[] encrypt(byte[] plainBytes, byte[] salt) throws Exception {
        if (!isEnabled()) {
            return plainBytes;
        }
        return FileEncryptionUtils.encrypt(plainBytes, cachedPassword, salt);
    }

    public byte[] decrypt(byte[] encryptedBytes, byte[] salt) throws Exception {
        if (!isEnabled()) {
            return encryptedBytes;
        }
        return FileEncryptionUtils.decrypt(encryptedBytes, cachedPassword, salt);
    }

    public byte[] getOrCreateSalt(Path storagePath) throws IOException {
        Path saltFile = storagePath.resolve(".encryption-salt");
        if (Files.exists(saltFile)) {
            return Files.readAllBytes(saltFile);
        }
        byte[] salt = FileEncryptionUtils.generateSalt();
        Files.createDirectories(storagePath);
        Files.write(saltFile, salt, StandardOpenOption.CREATE_NEW);
        return salt;
    }

    public boolean isEnabled() {
        return encryptionEnabled && cachedPassword != null;
    }
}
