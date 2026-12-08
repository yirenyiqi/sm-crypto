package com.antherd.smcrypto.core;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Converts the string and byte-array representations used by the npm API. */
public final class Bytes {
    private Bytes() {}

    public static byte[] array(Object input) {
        if (input instanceof byte[]) return (byte[]) input;
        if (input instanceof ByteBuffer) {
            ByteBuffer buffer = ((ByteBuffer) input).duplicate();
            byte[] bytes = new byte[buffer.remaining()];
            buffer.get(bytes);
            return bytes;
        }
        if (input instanceof int[]) {
            int[] values = (int[]) input;
            byte[] bytes = new byte[values.length];
            for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) values[i];
            return bytes;
        }
        if (input instanceof List) {
            List<?> values = (List<?>) input;
            byte[] bytes = new byte[values.size()];
            for (int i = 0; i < bytes.length; i++) bytes[i] = ((Number) values.get(i)).byteValue();
            return bytes;
        }
        throw new IllegalArgumentException("Expected a byte array");
    }

    public static int[] unsigned(byte[] input) {
        int[] result = new int[input.length];
        for (int i = 0; i < input.length; i++) result[i] = input[i] & 255;
        return result;
    }

    public static byte[] message(Object input, boolean sm2) {
        if (!(input instanceof String)) return array(input);
        String text = (String) input;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isSurrogate(c)) {
                if (!Character.isHighSurrogate(c) || i + 1 == text.length()
                        || !Character.isLowSurrogate(text.charAt(i + 1))) {
                    throw new IllegalArgumentException(sm2 ? "URI malformed" : "input is not supported");
                }
                i++;
            }
        }
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        // npm 0.5.9's SM3/SM4 encoder masks the first byte of a four-byte sequence with 0x1c.
        if (!sm2) {
            for (int i = 0; i < bytes.length; i++) {
                if ((bytes[i] & 0xf8) == 0xf0) bytes[i] &= (byte) 0xfc;
            }
        }
        return bytes;
    }

    public static String strictUtf8(byte[] data) {
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString();
        } catch (CharacterCodingException e) {
            throw new IllegalArgumentException("Malformed UTF-8 data", e);
        }
    }

    /** SM4 decodes by masking continuation bytes, including incomplete sequences. */
    public static String sm4Text(byte[] data) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < data.length; i++) {
            int first = data[i] & 255;
            int count;
            int point;
            if (first >= 0xf0 && first <= 0xf7) {
                count = 3;
                point = first & 7;
            } else if (first >= 0xe0 && first <= 0xef) {
                count = 2;
                point = first & 15;
            } else if (first >= 0xc0 && first <= 0xdf) {
                count = 1;
                point = first & 31;
            } else {
                count = 0;
                point = first;
            }
            for (int j = 0; j < count; j++) {
                i++;
                point = (point << 6) | (i < data.length ? data[i] & 63 : 0);
            }
            if (!Character.isValidCodePoint(point)) throw new IllegalArgumentException("Invalid code point " + point);
            text.appendCodePoint(point);
        }
        return text.toString();
    }

    /** SM3 left-pads odd-length keys. SM4 reads two digits at a time from the left. */
    public static byte[] hexOrArray(Object input, boolean leftPadOdd) {
        if (!(input instanceof String)) return array(input);
        String hex = (String) input;
        if (leftPadOdd && (hex.length() & 1) != 0) hex = "0" + hex;
        byte[] result = new byte[(hex.length() + 1) / 2];
        for (int i = 0; i < result.length; i++) {
            String pair = hex.substring(2 * i, Math.min(2 * i + 2, hex.length())).trim();
            // parseInt(pair, 16) reads the valid prefix; NaN becomes zero in byte operations.
            int sign = 1;
            int start = 0;
            if (pair.startsWith("-") || pair.startsWith("+")) {
                sign = pair.charAt(0) == '-' ? -1 : 1;
                start++;
            }
            int value = 0;
            for (int j = start; j < pair.length(); j++) {
                int digit = Hex.digit(pair.charAt(j));
                if (digit < 0) break;
                value = value * 16 + digit;
            }
            result[i] = (byte) (value * sign);
        }
        return result;
    }
}
