package com.joblens.cv.infrastructure.storage;

import com.joblens.cv.domain.exception.FileStorageException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocalFileStorageTest {

    private static final String KEY = "cv.pdf";
    private static final byte[] CONTENT = "%PDF-1.7 content".getBytes(StandardCharsets.US_ASCII);
    private static final String BLANK_KEY = "Storage key must not be blank";
    private static final String INVALID_KEY = "Invalid storage key";
    // Outside @TempDir, which is created inside java.io.tmpdir.
    private static final Path OUTSIDE_ABSOLUTE =
            Path.of(System.getProperty("java.io.tmpdir"), "joblens-" + UUID.randomUUID() + ".pdf").toAbsolutePath();

    @TempDir
    private Path tempDir;

    // Nested and not created yet, so store has to create it; "../" keys still land inside tempDir.
    private Path basePath;
    private LocalFileStorage storage;

    @BeforeEach
    void setUp() {
        basePath = tempDir.resolve("storage").resolve("cvs");
        storage = new LocalFileStorage(new StorageProperties(basePath));
    }

    // store / load

    @Test
    void store_newKey_loadReturnsSameContent() throws IOException {
        storage.store(KEY, new ByteArrayInputStream(CONTENT));

        try (InputStream loaded = storage.load(KEY)) {
            assertThat(loaded.readAllBytes()).isEqualTo(CONTENT);
        }
    }

    @Test
    void store_baseFolderMissing_createsBaseFolder() {
        storage.store(KEY, new ByteArrayInputStream(CONTENT));

        assertThat(basePath).isDirectory();
        assertThat(basePath.resolve(KEY)).hasBinaryContent(CONTENT);
    }

    @Test
    void store_existingKey_throwsAndKeepsOriginalContent() {
        storage.store(KEY, new ByteArrayInputStream(CONTENT));
        byte[] otherContent = "other".getBytes(StandardCharsets.US_ASCII);

        assertThatThrownBy(() -> storage.store(KEY, new ByteArrayInputStream(otherContent)))
                .isInstanceOf(FileStorageException.class)
                .hasMessage("File already exists");
        assertThat(basePath.resolve(KEY)).hasBinaryContent(CONTENT);
    }

    @Test
    void store_validKey_doesNotCloseInputStream() {
        CloseTrackingInputStream content = new CloseTrackingInputStream(CONTENT);

        storage.store(KEY, content);

        assertThat(content.closed).isFalse();
    }

    @Test
    void load_missingKey_throwsFileStorageException() {
        assertThatThrownBy(() -> storage.load(KEY))
                .isInstanceOf(FileStorageException.class)
                .hasMessage("File not found");
    }

    // delete

    @Test
    void delete_existingFile_removesFile() {
        storage.store(KEY, new ByteArrayInputStream(CONTENT));

        storage.delete(KEY);

        assertThat(basePath.resolve(KEY)).doesNotExist();
    }

    @Test
    void delete_missingFile_doesNothing() {
        assertThatCode(() -> storage.delete(KEY)).doesNotThrowAnyException();
    }

    @Test
    void delete_nonEmptyDirectory_throwsFileStorageException() throws IOException {
        Path directory = Files.createDirectories(basePath.resolve("folder"));
        Files.write(directory.resolve(KEY), CONTENT);

        assertThatThrownBy(() -> storage.delete("folder"))
                .isInstanceOf(FileStorageException.class)
                .hasMessage("Could not delete file");
        assertThat(directory.resolve(KEY)).exists();
    }

    // invalid keys

    @ParameterizedTest
    @MethodSource("invalidKeys")
    void store_invalidKey_throwsWithoutWritingAnyFile(String key, String message) throws IOException {
        assertThatThrownBy(() -> storage.store(key, new ByteArrayInputStream(CONTENT)))
                .isInstanceOf(FileStorageException.class)
                .hasMessage(message);
        try (Stream<Path> files = Files.walk(tempDir)) {
            assertThat(files.filter(Files::isRegularFile)).isEmpty();
        }
        assertThat(OUTSIDE_ABSOLUTE).doesNotExist();
    }

    @ParameterizedTest
    @MethodSource("invalidKeys")
    void load_invalidKey_throwsFileStorageException(String key, String message) {
        assertThatThrownBy(() -> storage.load(key))
                .isInstanceOf(FileStorageException.class)
                .hasMessage(message);
    }

    @ParameterizedTest
    @MethodSource("invalidKeys")
    void delete_invalidKey_throwsWithoutDeletingOutsideFile(String key, String message) throws IOException {
        Path outsideFile = Files.write(Files.createDirectories(basePath).resolveSibling("outside.pdf"), CONTENT);

        assertThatThrownBy(() -> storage.delete(key))
                .isInstanceOf(FileStorageException.class)
                .hasMessage(message);
        assertThat(outsideFile).exists();
    }

    private static Stream<Arguments> invalidKeys() {
        return Stream.of(
                Arguments.of(null, BLANK_KEY),
                Arguments.of("", BLANK_KEY),
                Arguments.of("   ", BLANK_KEY),
                Arguments.of("../outside.pdf", INVALID_KEY),
                Arguments.of(OUTSIDE_ABSOLUTE.toString(), INVALID_KEY),
                Arguments.of(".", INVALID_KEY),
                Arguments.of("\0", INVALID_KEY)
        );
    }

    private static class CloseTrackingInputStream extends ByteArrayInputStream {

        private boolean closed;

        CloseTrackingInputStream(byte[] content) {
            super(content);
        }

        @Override
        public void close() throws IOException {
            closed = true;
            super.close();
        }
    }
}
