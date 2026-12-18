package ir.ArkByte.hamyar.appointment.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Set;
import java.util.zip.CRC32;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import ir.ArkByte.hamyar.common.exception.FieldValidationException;
import ir.ArkByte.hamyar.common.exception.PayloadTooLargeException;
import ir.ArkByte.hamyar.common.exception.UnsupportedMediaTypeException;

/**
 * Shared structural file validation for private medical and prescription documents.
 *
 * <p>PDF, JPEG and PNG are accepted up to 10 MiB. Validation checks the declared type, the file
 * name, the size and the file structure/header; it is not a full document parser.</p>
 */
@Component
public class DocumentFileValidator {

    /** 10 MiB, matching {@code ck_meddocs_size} and {@code ck_presc_docs_size}. */
    public static final long MAX_FILE_SIZE_BYTES = 10L * 1024 * 1024;

    /** Bounds decoded image header dimensions without decoding pixel data. */
    private static final int MAX_IMAGE_DIMENSION = 20_000;
    private static final long MAX_IMAGE_PIXELS = 50_000_000L;
    private static final int PDF_TAIL_SCAN_BYTES = 1024;

    private static final Set<String> ALLOWED_MIME_TYPES =
            Set.of("application/pdf", "image/jpeg", "image/png");

    public ValidatedFile validate(MultipartFile file, String subject) {
        return validate(file, subject, subject);
    }

    public ValidatedFile validate(MultipartFile file, String subject, String sizeLabel) {
        if (file == null || file.isEmpty()) {
            throw new FieldValidationException("file", "فایل " + subject + " الزامی است");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new PayloadTooLargeException("حجم فایل " + sizeLabel + " بیش از ۱۰ مگابایت است");
        }
        String fileName = validateFileName(file.getOriginalFilename());
        String declaredMime = normalizeMime(file.getContentType());
        if (declaredMime == null || !ALLOWED_MIME_TYPES.contains(declaredMime)) {
            throw new UnsupportedMediaTypeException("نوع فایل پشتیبانی نمی‌شود");
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException exception) {
            throw new IllegalStateException("خواندن فایل بارگذاری‌شده ممکن نشد", exception);
        }
        if (content.length == 0) {
            throw new FieldValidationException("file", "فایل " + subject + " خالی است");
        }
        if (content.length > MAX_FILE_SIZE_BYTES) {
            throw new PayloadTooLargeException("حجم فایل " + sizeLabel + " بیش از ۱۰ مگابایت است");
        }
        if (!matchesSignature(declaredMime, content)) {
            throw new UnsupportedMediaTypeException(
                    "محتوای فایل با نوع اعلام‌شده مطابقت ندارد");
        }
        return new ValidatedFile(fileName, declaredMime, content);
    }

    private static String validateFileName(String originalFilename) {
        String fileName = originalFilename == null ? "" : originalFilename.trim();
        if (fileName.isEmpty()
                || fileName.length() > 255
                || fileName.contains("/")
                || fileName.contains("\\")
                || fileName.contains("..")
                || fileName.chars().anyMatch(ch -> ch < 0x20 || ch == 0x7f)) {
            throw new FieldValidationException("file", "نام فایل معتبر نیست");
        }
        return fileName;
    }

    private static String normalizeMime(String contentType) {
        if (contentType == null) {
            return null;
        }
        String base = contentType.split(";", 2)[0].trim().toLowerCase();
        return base.isEmpty() ? null : base;
    }

    private static boolean matchesSignature(String mimeType, byte[] content) {
        return switch (mimeType) {
            case "application/pdf" -> hasValidPdfStructure(content);
            case "image/jpeg" -> hasValidJpegStructure(content);
            case "image/png" -> hasValidPngStructure(content);
            default -> false;
        };
    }

    /**
     * Checks the PDF header version, required object/xref markers and the trailing EOF marker.
     * The project has no PDF parser library, so this is a structural check rather than a full
     * parse.
     */
    private static boolean hasValidPdfStructure(byte[] content) {
        if (content.length < 16
                || content[0] != '%' || content[1] != 'P' || content[2] != 'D'
                || content[3] != 'F' || content[4] != '-') {
            return false;
        }
        String version = new String(content, 5, 3, StandardCharsets.US_ASCII);
        if (!"1.0".equals(version) && !"1.1".equals(version) && !"1.2".equals(version)
                && !"1.3".equals(version) && !"1.4".equals(version) && !"1.5".equals(version)
                && !"1.6".equals(version) && !"1.7".equals(version) && !"2.0".equals(version)) {
            return false;
        }
        if (!isPdfWhitespace(content[8])) {
            return false;
        }
        if (!containsAscii(content, "obj")
                || !containsAscii(content, "endobj")
                || !containsAscii(content, "startxref")) {
            return false;
        }
        int tailStart = Math.max(0, content.length - PDF_TAIL_SCAN_BYTES);
        int lastEof = -1;
        for (int i = tailStart; i <= content.length - 5; i++) {
            if (content[i] == '%' && content[i + 1] == '%' && content[i + 2] == 'E'
                    && content[i + 3] == 'O' && content[i + 4] == 'F') {
                lastEof = i;
            }
        }
        if (lastEof < 0) {
            return false;
        }
        for (int i = lastEof + 5; i < content.length; i++) {
            if (!isPdfWhitespace(content[i])) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasValidJpegStructure(byte[] content) {
        if (content.length < 4
                || (content[0] & 0xFF) != 0xFF
                || (content[1] & 0xFF) != 0xD8
                || (content[2] & 0xFF) != 0xFF
                || (content[content.length - 2] & 0xFF) != 0xFF
                || (content[content.length - 1] & 0xFF) != 0xD9) {
            return false;
        }
        return hasReadableImage(content, "JPEG");
    }

    private static boolean hasValidPngStructure(byte[] content) {
        if (content.length < 8 + 12 + 13 + 12
                || (content[0] & 0xFF) != 0x89 || content[1] != 'P' || content[2] != 'N'
                || content[3] != 'G' || content[4] != 0x0D || content[5] != 0x0A
                || content[6] != 0x1A || content[7] != 0x0A) {
            return false;
        }
        CRC32 crc = new CRC32();
        boolean seenIhdr = false;
        boolean seenIdat = false;
        int offset = 8;
        while (offset + 12 <= content.length) {
            long length = readUnsignedInt(content, offset);
            if (length > content.length - offset - 12) {
                return false;
            }
            int typeStart = offset + 4;
            int dataStart = offset + 8;
            int dataLength = (int) length;
            int crcStart = dataStart + dataLength;
            long expectedCrc = readUnsignedInt(content, crcStart);
            for (int i = 0; i < 4; i++) {
                byte ch = content[typeStart + i];
                if (!((ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z'))) {
                    return false;
                }
            }
            crc.reset();
            crc.update(content, typeStart, 4 + dataLength);
            if (crc.getValue() != expectedCrc) {
                return false;
            }
            String type = new String(content, typeStart, 4, StandardCharsets.US_ASCII);
            if (!seenIhdr) {
                if (!"IHDR".equals(type) || dataLength != 13) {
                    return false;
                }
                long width = readUnsignedInt(content, dataStart);
                long height = readUnsignedInt(content, dataStart + 4);
                if (width <= 0 || height <= 0
                        || width > MAX_IMAGE_DIMENSION || height > MAX_IMAGE_DIMENSION
                        || width * height > MAX_IMAGE_PIXELS) {
                    return false;
                }
                seenIhdr = true;
            } else if ("IHDR".equals(type)) {
                return false;
            }
            if ("IDAT".equals(type)) {
                seenIdat = true;
            }
            offset = crcStart + 4;
            if ("IEND".equals(type)) {
                if (dataLength != 0 || !seenIdat || offset != content.length) {
                    return false;
                }
                return hasReadableImage(content, "png");
            }
        }
        return false;
    }

    private static boolean hasReadableImage(byte[] content, String expectedFormat) {
        try (ImageInputStream input =
                     ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
            if (input == null) {
                return false;
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                return false;
            }
            ImageReader reader = readers.next();
            try {
                if (!reader.getFormatName().equalsIgnoreCase(expectedFormat)) {
                    return false;
                }
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                return width > 0 && height > 0
                        && width <= MAX_IMAGE_DIMENSION && height <= MAX_IMAGE_DIMENSION
                        && (long) width * height <= MAX_IMAGE_PIXELS;
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException exception) {
            return false;
        }
    }

    private static long readUnsignedInt(byte[] data, int offset) {
        return ((long) (data[offset] & 0xFF) << 24)
                | ((long) (data[offset + 1] & 0xFF) << 16)
                | ((long) (data[offset + 2] & 0xFF) << 8)
                | (data[offset + 3] & 0xFFL);
    }

    private static boolean containsAscii(byte[] content, String needle) {
        byte[] pattern = needle.getBytes(StandardCharsets.US_ASCII);
        outer:
        for (int i = 0; i <= content.length - pattern.length; i++) {
            for (int j = 0; j < pattern.length; j++) {
                if (content[i + j] != pattern[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    private static boolean isPdfWhitespace(byte value) {
        return value == 0 || value == 9 || value == 10 || value == 12 || value == 13
                || value == 32;
    }

    /** Validated file metadata and bytes ready for private storage. */
    public record ValidatedFile(String fileName, String mimeType, byte[] content) {
    }
}
