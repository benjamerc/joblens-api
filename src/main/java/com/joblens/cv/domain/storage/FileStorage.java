package com.joblens.cv.domain.storage;

import com.joblens.cv.domain.exception.FileStorageException;

import java.io.InputStream;

public interface FileStorage {

    /**
     * Saves the content under the given key. Does not close the stream; the caller owns it.
     *
     * @throws FileStorageException if the key already exists or the content cannot be written
     */
    void store(String storageKey, InputStream content);

    /**
     * Returns a stream with the file content. The caller must close it.
     *
     * @throws FileStorageException if the key does not exist or the file cannot be read
     */
    InputStream load(String storageKey);

    /**
     * Idempotent: if the file does not exist, does nothing.
     *
     * @throws FileStorageException if the file exists but cannot be deleted
     */
    void delete(String storageKey);
}
