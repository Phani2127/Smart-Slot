package com.smartslot.storage;

import com.smartslot.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ImageUploadValidatorTest {

    @Test
    void acceptsRealJpegPngAndWebpSignatures() {
        byte[] jpeg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, 1};
        byte[] png = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13};
        byte[] webp = new byte[]{'R', 'I', 'F', 'F', 1, 2, 3, 4, 'W', 'E', 'B', 'P'};

        assertEquals(".jpg", ImageUploadValidator.validate(
                new MockMultipartFile("file", "a.jpg", "image/jpeg", jpeg)).extension());
        assertEquals(".png", ImageUploadValidator.validate(
                new MockMultipartFile("file", "a.png", "image/png", png)).extension());
        assertEquals(".webp", ImageUploadValidator.validate(
                new MockMultipartFile("file", "a.webp", "image/webp", webp)).extension());
    }

    @Test
    void rejectsSpoofedHtmlOrSvgClaimingToBeJpeg() {
        byte[] html = "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile spoofed = new MockMultipartFile("file", "evil.jpg", "image/jpeg", html);
        assertThrows(BadRequestException.class, () -> ImageUploadValidator.validate(spoofed));
    }

    @Test
    void rejectsMismatchedDeclaredContentType() {
        byte[] png = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13};
        MockMultipartFile mismatch = new MockMultipartFile("file", "fake.jpg", "image/jpeg", png);
        assertThrows(BadRequestException.class, () -> ImageUploadValidator.validate(mismatch));
    }

    @Test
    void rejectsOversizedFile() {
        byte[] big = new byte[(int) ImageUploadValidator.MAX_IMAGE_BYTES + 1];
        big[0] = (byte) 0xFF;
        big[1] = (byte) 0xD8;
        big[2] = (byte) 0xFF;
        MockMultipartFile file = new MockMultipartFile("file", "big.jpg", "image/jpeg", big);
        assertThrows(BadRequestException.class, () -> ImageUploadValidator.validate(file));
    }
}
