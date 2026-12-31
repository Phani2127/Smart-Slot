package com.smartslot.storage;

import com.smartslot.exception.BadRequestException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Set;

/**
 * Validates uploaded images by checking BOTH file size/declared MIME type AND real
 * binary magic-byte signatures (preventing spoofed Content-Type uploads such as HTML/SVG/scripts).
 */
public final class ImageUploadValidator {

    public record ValidatedImage(String contentType, String extension) {
    }

    public static final long MAX_IMAGE_BYTES = 5 * 1024 * 1024L;
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg", "image/png", "image/webp"
    );

    private ImageUploadValidator() {
    }

    public static ValidatedImage validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Image file must not be empty");
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            throw new BadRequestException("Image file size must not exceed 5 MB");
        }

        String declared = file.getContentType() == null ? "" : file.getContentType().trim().toLowerCase();
        if (!ALLOWED_CONTENT_TYPES.contains(declared)) {
            throw new BadRequestException("Only JPEG, PNG, and WebP images are supported");
        }

        byte[] header = new byte[12];
        int bytesRead;
        try (InputStream in = file.getInputStream()) {
            bytesRead = in.readNBytes(header, 0, header.length);
        } catch (IOException ex) {
            throw new BadRequestException("Could not read uploaded image");
        }

        ValidatedImage detected = detectByMagicBytes(header, bytesRead);
        if (detected == null) {
            throw new BadRequestException("Uploaded file content is not a valid JPEG, PNG, or WebP image");
        }
        if (!detected.contentType().equals(declared)) {
            throw new BadRequestException("Uploaded file type does not match its actual image content");
        }
        return detected;
    }

    /** Detects real image format from magic bytes; returns null if unrecognized. */
    public static ValidatedImage detectByMagicBytes(byte[] h, int len) {
        if (len >= 3
                && (h[0] & 0xFF) == 0xFF
                && (h[1] & 0xFF) == 0xD8
                && (h[2] & 0xFF) == 0xFF) {
            return new ValidatedImage("image/jpeg", ".jpg");
        }
        if (len >= 8
                && (h[0] & 0xFF) == 0x89
                && h[1] == 'P' && h[2] == 'N' && h[3] == 'G'
                && h[4] == 0x0D && h[5] == 0x0A && h[6] == 0x1A && h[7] == 0x0A) {
            return new ValidatedImage("image/png", ".png");
        }
        if (len >= 12
                && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P') {
            return new ValidatedImage("image/webp", ".webp");
        }
        return null;
    }
}
