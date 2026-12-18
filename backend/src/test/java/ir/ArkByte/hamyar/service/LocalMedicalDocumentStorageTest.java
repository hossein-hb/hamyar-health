package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ir.ArkByte.hamyar.appointment.service.LocalMedicalDocumentStorage;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;

/** Filesystem isolation and cleanup behaviour of the private document storage. */
class LocalMedicalDocumentStorageTest {

    @TempDir
    Path tempDir;

    private static void createSymlinkOrSkip(Path link, Path target) {
        try {
            Files.createSymbolicLink(link, target);
        } catch (UnsupportedOperationException | IOException exception) {
            Assumptions.assumeTrue(false, "symbolic links are unavailable: " + exception);
        }
    }

    @Test
    @DisplayName("stored bytes are written below the root under an opaque generated key")
    void storeAndLoadUnderRoot() throws Exception {
        LocalMedicalDocumentStorage storage =
                new LocalMedicalDocumentStorage(tempDir.resolve("private").toString());
        byte[] content = "synthetic-content".getBytes(StandardCharsets.UTF_8);

        String key = storage.store(501L, content);

        assertTrue(key.startsWith("appointments/501/"));
        assertFalse(key.contains(".."));
        assertFalse(key.contains("\\"));
        assertTrue(Files.exists(tempDir.resolve("private").resolve(key)));
        assertArrayEquals(content, storage.load(key));
    }

    @Test
    @DisplayName("delete removes the object and is idempotent")
    void deleteRemovesObject() {
        LocalMedicalDocumentStorage storage =
                new LocalMedicalDocumentStorage(tempDir.resolve("private").toString());
        String key = storage.store(9L, new byte[]{1, 2, 3});

        storage.delete(key);
        assertThrows(ResourceNotFoundException.class, () -> storage.load(key));
        storage.delete(key);
    }

    @Test
    @DisplayName("path traversal, absolute paths and forged keys are rejected")
    void rejectsUnsafeKeys() {
        LocalMedicalDocumentStorage storage =
                new LocalMedicalDocumentStorage(tempDir.resolve("private").toString());

        for (String key : new String[]{"../escape", "appointments/../../escape", "/etc/passwd",
                "appointments\\501\\x", "appointments/501/..", "", " ", "a//b",
                "appointments/./501/x"}) {
            assertThrows(IllegalArgumentException.class, () -> storage.load(key),
                    "expected rejection for key: " + key);
        }
    }

    @Test
    @DisplayName("loading a missing object reports not found")
    void missingObjectIsNotFound() {
        LocalMedicalDocumentStorage storage =
                new LocalMedicalDocumentStorage(tempDir.resolve("private").toString());

        assertThrows(ResourceNotFoundException.class,
                () -> storage.load("appointments/501/missing"));
    }

    @Test
    @DisplayName("blank storage directory is rejected at construction")
    void blankRootIsRejected() {
        assertThrows(IllegalStateException.class, () -> new LocalMedicalDocumentStorage("  "));
    }

    @Test
    @DisplayName("invalid store inputs are rejected")
    void invalidStoreInputsAreRejected() {
        LocalMedicalDocumentStorage storage =
                new LocalMedicalDocumentStorage(tempDir.resolve("private").toString());

        assertThrows(IllegalArgumentException.class, () -> storage.store(0L, new byte[]{1}));
        assertThrows(IllegalArgumentException.class, () -> storage.store(1L, new byte[0]));
        assertFalse(Files.exists(tempDir.resolve("private")));
    }

    @Test
    @DisplayName("a symlinked appointments directory cannot redirect a write outside the root")
    void symlinkedDirectoryCannotRedirectWrite() throws Exception {
        Path root = tempDir.resolve("private");
        Path outside = tempDir.resolve("outside");
        Files.createDirectories(root);
        Files.createDirectories(outside);
        createSymlinkOrSkip(root.resolve("appointments"), outside);
        LocalMedicalDocumentStorage storage = new LocalMedicalDocumentStorage(root.toString());

        assertThrows(IllegalStateException.class,
                () -> storage.store(501L, new byte[]{1, 2, 3}));

        try (var entries = Files.list(outside)) {
            assertEquals(0, entries.count());
        }
    }

    @Test
    @DisplayName("a symlinked appointment directory cannot redirect a write outside the root")
    void symlinkedAppointmentDirectoryCannotRedirectWrite() throws Exception {
        Path root = tempDir.resolve("private");
        Path outside = tempDir.resolve("outside");
        Files.createDirectories(root.resolve("appointments"));
        Files.createDirectories(outside);
        createSymlinkOrSkip(root.resolve("appointments").resolve("501"), outside);
        LocalMedicalDocumentStorage storage = new LocalMedicalDocumentStorage(root.toString());

        assertThrows(IllegalStateException.class,
                () -> storage.store(501L, new byte[]{1, 2, 3}));

        try (var entries = Files.list(outside)) {
            assertEquals(0, entries.count());
        }
    }

    @Test
    @DisplayName("a symlinked file cannot be read or used to delete an outside target")
    void symlinkedFileCannotBeReadOrDeleteOutsideTarget() throws Exception {
        Path root = tempDir.resolve("private");
        Path outside = tempDir.resolve("outside");
        Path secret = outside.resolve("secret.pdf");
        Files.createDirectories(root.resolve("appointments").resolve("501"));
        Files.createDirectories(outside);
        Files.writeString(secret, "outside-secret");
        createSymlinkOrSkip(root.resolve("appointments").resolve("501").resolve("key"),
                secret);
        LocalMedicalDocumentStorage storage = new LocalMedicalDocumentStorage(root.toString());

        assertThrows(ResourceNotFoundException.class,
                () -> storage.load("appointments/501/key"));

        storage.delete("appointments/501/key");
        assertTrue(Files.exists(secret));
        assertEquals("outside-secret", Files.readString(secret));
    }
}
