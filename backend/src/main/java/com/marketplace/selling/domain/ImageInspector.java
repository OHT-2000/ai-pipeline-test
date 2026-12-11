package com.marketplace.selling.domain;

import java.util.Optional;

/**
 * RULE-510: the declared content type is not trusted. Dimensions and the real format come from the bytes,
 * so an SVG or HTML payload cannot pass as a JPEG.
 */
public final class ImageInspector {

    private static final int PNG_SIGNATURE = 0x89504E47;
    private static final int JPEG_SIGNATURE = 0xFFD8FF;
    private static final int PNG_HEADER_BYTES = 24;
    private static final int PNG_WIDTH_OFFSET = 16;
    private static final int PNG_HEIGHT_OFFSET = 20;
    private static final int MIN_JPEG_LENGTH = 4;
    private static final int MAX_DIMENSION = 12000;

    private ImageInspector() {
    }

    public static Optional<ImageInfo> inspect(byte[] bytes) {
        if (bytes == null || bytes.length < MIN_JPEG_LENGTH) {
            return Optional.empty();
        }
        int head = ((bytes[0] & 0xFF) << 24) | ((bytes[1] & 0xFF) << 16) | ((bytes[2] & 0xFF) << 8)
                | (bytes[3] & 0xFF);
        if (head == PNG_SIGNATURE) {
            return png(bytes);
        }
        if ((head >>> 8) == JPEG_SIGNATURE) {
            return jpeg(bytes);
        }
        return Optional.empty();
    }

    private static Optional<ImageInfo> png(byte[] bytes) {
        if (bytes.length < PNG_HEADER_BYTES) {
            return Optional.empty();
        }
        int width = readInt(bytes, PNG_WIDTH_OFFSET);
        int height = readInt(bytes, PNG_HEIGHT_OFFSET);
        return dimensions("image/png", width, height, bytes.length);
    }

    private static Optional<ImageInfo> jpeg(byte[] bytes) {
        int index = 2;
        while (index + 9 < bytes.length) {
            if ((bytes[index] & 0xFF) != 0xFF) {
                index++;
                continue;
            }
            int marker = bytes[index + 1] & 0xFF;
            if (marker >= 0xC0 && marker <= 0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) {
                int height = ((bytes[index + 5] & 0xFF) << 8) | (bytes[index + 6] & 0xFF);
                int width = ((bytes[index + 7] & 0xFF) << 8) | (bytes[index + 8] & 0xFF);
                return dimensions("image/jpeg", width, height, bytes.length);
            }
            int length = ((bytes[index + 2] & 0xFF) << 8) | (bytes[index + 3] & 0xFF);
            if (length <= 0) {
                return Optional.empty();
            }
            index += 2 + length;
        }
        return Optional.empty();
    }

    private static Optional<ImageInfo> dimensions(String contentType, int width, int height, long byteSize) {
        if (width <= 0 || height <= 0 || width > MAX_DIMENSION || height > MAX_DIMENSION) {
            return Optional.empty();
        }
        return Optional.of(new ImageInfo(contentType, width, height, byteSize));
    }

    private static int readInt(byte[] bytes, int offset) {
        return ((bytes[offset] & 0xFF) << 24) | ((bytes[offset + 1] & 0xFF) << 16)
                | ((bytes[offset + 2] & 0xFF) << 8) | (bytes[offset + 3] & 0xFF);
    }
}
