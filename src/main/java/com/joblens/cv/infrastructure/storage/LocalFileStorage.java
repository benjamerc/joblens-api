package com.joblens.cv.infrastructure.storage;

import com.joblens.cv.domain.exception.FileStorageException;
import com.joblens.cv.domain.storage.FileStorage;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

@Component
public class LocalFileStorage implements FileStorage {

    private final Path basePath;

    public LocalFileStorage(StorageProperties properties) {
        this.basePath = properties.basePath().toAbsolutePath().normalize();
    }

    @Override
    public void store(String storageKey, InputStream content) {
        Path target = resolve(storageKey);
        try {
            Files.createDirectories(basePath);
            Files.copy(content, target);
        } catch (FileAlreadyExistsException e) {
            throw new FileStorageException("File already exists", e);
        } catch (IOException e) {
            throw new FileStorageException("Could not store file", e);
        }
    }

    @Override
    public InputStream load(String storageKey) {
        Path target = resolve(storageKey);
        try {
            return Files.newInputStream(target);
        } catch (NoSuchFileException e) {
            throw new FileStorageException("File not found", e);
        } catch (IOException e) {
            throw new FileStorageException("Could not read file", e);
        }
    }

    @Override
    public void delete(String storageKey) {
        Path target = resolve(storageKey);
        try {
            Files.deleteIfExists(target);
        } catch (IOException e) {
            throw new FileStorageException("Could not delete file", e);
        }
    }

    private Path resolve(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            throw new FileStorageException("Storage key must not be blank");
        }
        Path resolved;
        try {
            resolved = basePath.resolve(storageKey).normalize();
        } catch (InvalidPathException e) {
            throw new FileStorageException("Invalid storage key", e);
        }
        if (!resolved.startsWith(basePath) || resolved.equals(basePath)) {
            throw new FileStorageException("Invalid storage key");
        }
        return resolved;
    }
}
