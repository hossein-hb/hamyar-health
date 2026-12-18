package ir.ArkByte.hamyar.appointment.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;

/**
 * Local private filesystem storage for medical documents.
 *
 * <p>The root directory must not be a public web root. Every key is generated here from the
 * appointment id and a random UUID. Reads and writes resolve the key below the real root and
 * reject symbolic links on every path component, so a link planted inside the storage tree cannot
 * redirect access outside it.</p>
 */
@Component
public class LocalMedicalDocumentStorage implements MedicalDocumentStorage {

    private static final Logger log = LoggerFactory.getLogger(LocalMedicalDocumentStorage.class);
    private static final Pattern STORAGE_KEY_PATTERN =
            Pattern.compile("^[A-Za-z0-9][A-Za-z0-9/_.-]*$");

    private final Path root;

    public LocalMedicalDocumentStorage(
            @Value("${hamyar.documents.storage-dir:./storage/medical-documents}")
            String storageDirectory) {
        if (storageDirectory == null || storageDirectory.isBlank()) {
            throw new IllegalStateException("hamyar.documents.storage-dir must not be blank");
        }
        this.root = Path.of(storageDirectory).toAbsolutePath().normalize();
    }

    @Override
    public String store(Long appointmentId, byte[] content) {
        if (appointmentId == null || appointmentId <= 0) {
            throw new IllegalArgumentException("appointmentId must be positive");
        }
        if (content == null || content.length == 0) {
            throw new IllegalArgumentException("content must not be empty");
        }
        String storageKey = "appointments/" + appointmentId + "/" + UUID.randomUUID();
        Path base = realRootForWrite();
        Path appointmentDirectory = base.resolve("appointments")
                .resolve(Long.toString(appointmentId));
        ensureSafeDirectory(base, appointmentDirectory);
        Path target = appointmentDirectory.resolve(storageKey.substring(storageKey.lastIndexOf('/') + 1));
        if (!target.startsWith(base) || target.equals(base)) {
            throw new IllegalStateException("storage key escapes the storage root");
        }
        try {
            Files.write(target, content, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE,
                    LinkOption.NOFOLLOW_LINKS);
            return storageKey;
        } catch (IOException exception) {
            throw new IllegalStateException("ذخیره فایل سند ممکن نشد", exception);
        }
    }

    @Override
    public byte[] load(String storageKey) {
        validateStorageKey(storageKey);
        Path base = realRootForRead();
        Path source = resolveLexical(base, storageKey);
        verifySafeExistingFile(base, source);
        try (InputStream input = Files.newInputStream(source, LinkOption.NOFOLLOW_LINKS)) {
            return input.readAllBytes();
        } catch (NoSuchFileException exception) {
            throw new ResourceNotFoundException("فایل سندی یافت نشد");
        } catch (IOException exception) {
            throw new IllegalStateException("خواندن فایل سند ممکن نشد", exception);
        }
    }

    @Override
    public void delete(String storageKey) {
        try {
            validateStorageKey(storageKey);
            Path base = realRootForRead();
            Path target = resolveLexical(base, storageKey);
            verifySafeParentDirectories(base, target);
            Files.deleteIfExists(target);
        } catch (RuntimeException | IOException exception) {
            log.warn("could not remove a medical document object during cleanup");
        }
    }

    private Path realRootForWrite() {
        try {
            Files.createDirectories(root);
            Path real = root.toRealPath();
            if (!Files.isDirectory(real, LinkOption.NOFOLLOW_LINKS)) {
                throw new IllegalStateException("storage root is not a directory");
            }
            return real;
        } catch (IOException exception) {
            throw new IllegalStateException("آماده‌سازی مسیر ذخیره‌سازی سند ممکن نشد", exception);
        }
    }

    private Path realRootForRead() {
        if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS)) {
            throw new ResourceNotFoundException("فایل سندی یافت نشد");
        }
        try {
            Path real = root.toRealPath();
            if (!Files.isDirectory(real, LinkOption.NOFOLLOW_LINKS)) {
                throw new ResourceNotFoundException("فایل سندی یافت نشد");
            }
            return real;
        } catch (NoSuchFileException exception) {
            throw new ResourceNotFoundException("فایل سندی یافت نشد");
        } catch (IOException exception) {
            throw new IllegalStateException("خواندن مسیر ذخیره‌سازی سند ممکن نشد", exception);
        }
    }

    private static void validateStorageKey(String storageKey) {
        if (storageKey == null
                || storageKey.isBlank()
                || storageKey.length() > 500
                || storageKey.contains("..")
                || storageKey.contains("\\")
                || storageKey.contains("//")
                || !STORAGE_KEY_PATTERN.matcher(storageKey).matches()) {
            throw new IllegalArgumentException("invalid storage key");
        }
        for (String part : storageKey.split("/", -1)) {
            if (part.isEmpty() || ".".equals(part) || "..".equals(part)) {
                throw new IllegalArgumentException("invalid storage key");
            }
        }
    }

    private static Path resolveLexical(Path base, String storageKey) {
        Path resolved = base.resolve(storageKey).normalize();
        if (!resolved.startsWith(base) || resolved.equals(base)) {
            throw new IllegalArgumentException("storage key escapes the storage root");
        }
        return resolved;
    }

    private static void ensureSafeDirectory(Path base, Path directory) {
        Path relative = base.relativize(directory);
        if (relative.isAbsolute() || relative.startsWith("..")) {
            throw new IllegalStateException("storage directory escapes the storage root");
        }
        Path current = base;
        for (Path part : relative) {
            String name = part.toString();
            if (name.isEmpty() || ".".equals(name) || "..".equals(name)) {
                throw new IllegalStateException("invalid storage directory");
            }
            current = current.resolve(name);
            try {
                if (!Files.exists(current, LinkOption.NOFOLLOW_LINKS)) {
                    Files.createDirectory(current);
                }
            } catch (FileAlreadyExistsException ignored) {
                // Re-check the existing entry below with NOFOLLOW_LINKS.
            } catch (IOException exception) {
                throw new IllegalStateException("ایجاد مسیر ذخیره‌سازی سند ممکن نشد", exception);
            }
            if (Files.isSymbolicLink(current)
                    || !Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) {
                throw new IllegalStateException("unsafe storage directory");
            }
        }
    }

    private static void verifySafeExistingFile(Path base, Path file) {
        Path relative = base.relativize(file);
        Path current = base;
        int index = 0;
        int parts = relative.getNameCount();
        for (Path part : relative) {
            current = current.resolve(part.toString());
            index++;
            boolean last = index == parts;
            if (Files.isSymbolicLink(current)) {
                throw new ResourceNotFoundException("فایل سندی یافت نشد");
            }
            if (last) {
                if (!Files.isRegularFile(current, LinkOption.NOFOLLOW_LINKS)) {
                    throw new ResourceNotFoundException("فایل سندی یافت نشد");
                }
            } else if (!Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) {
                throw new ResourceNotFoundException("فایل سندی یافت نشد");
            }
        }
    }

    private static void verifySafeParentDirectories(Path base, Path file) throws IOException {
        Path parent = file.getParent();
        if (parent == null || !parent.startsWith(base)) {
            throw new IllegalArgumentException("storage key escapes the storage root");
        }
        Path relative = base.relativize(parent);
        Path current = base;
        for (Path part : relative) {
            current = current.resolve(part.toString());
            if (Files.isSymbolicLink(current)
                    || !Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("unsafe storage directory");
            }
        }
    }
}
