package com.antherd.smcrypto.sm4;

import com.antherd.smcrypto.core.Bytes;
import com.antherd.smcrypto.core.Hex;
import com.antherd.smcrypto.core.SM4Engine;

import javax.script.ScriptException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public class Sm4 {
    public static SecureRandom RANDOM = new SecureRandom();

    public static String generateKeyHex() {
        byte[] key = new byte[16];
        RANDOM.nextBytes(key);
        return Hex.encode(key);
    }

    public static String encrypt(Object msg, Object key) { return (String) encrypt(msg, key, null); }
    public static String decrypt(Object data, Object key) { return (String) decrypt(data, key, null); }

    public static Object encrypt(Object msg, Object key, Object options) { return crypt(msg, key, options, true); }
    public static Object decrypt(Object data, Object key, Object options) { return crypt(data, key, options, false); }

    public static String encrypt(String msg, String key) throws ScriptException {
        return encrypt((Object) msg, key);
    }

    public static String decrypt(String data, String key) throws ScriptException {
        return decrypt((Object) data, key);
    }

    public static String encrypt(String msg, String key, Sm4Options options) throws ScriptException {
        return (String) encrypt((Object) msg, key, options);
    }

    public static String decrypt(String data, String key, Sm4Options options) throws ScriptException {
        return (String) decrypt((Object) data, key, options);
    }

    private static Map<?, ?> options(Object value) {
        if (value == null) return Collections.emptyMap();
        if (value instanceof Map) return (Map<?, ?>) value;
        Sm4Options bean = (Sm4Options) value;
        Map<String, String> map = new HashMap<>();
        if (bean.getPadding() != null) map.put("padding", bean.getPadding());
        map.put("mode", bean.getMode());
        map.put("iv", bean.getIv());
        return map;
    }

    private static Object crypt(Object input, Object key, Object options, boolean encrypt) {
        Map<?, ?> opts = options(options);
        byte[] iv = null;
        if ("cbc".equals(opts.get("mode"))) {
            Object value = opts.get("iv");
            if (value == null) throw new IllegalArgumentException("iv is invalid");
            iv = Bytes.hexOrArray(value, false);
            if (iv.length != 16) throw new IllegalArgumentException("iv is invalid");
        }
        byte[] keyBytes = Bytes.hexOrArray(key, false);
        if (keyBytes.length != 16) throw new IllegalArgumentException("key is invalid");
        byte[] data = encrypt ? Bytes.message(input, false) : Bytes.hexOrArray(input, false);
        Object padding = opts.containsKey("padding") ? opts.get("padding") : "pkcs#7";
        boolean padded = "pkcs#7".equals(padding) || "pkcs#5".equals(padding);
        byte[] out = SM4Engine.crypt(data, keyBytes, iv, encrypt, padded);
        if ("array".equals(opts.get("output"))) return Bytes.unsigned(out);
        return encrypt ? Hex.encode(out) : Bytes.sm4Text(out);
    }

    public static byte[] hexToBytes(String hex) {
        if ((hex.length() & 1) != 0) hex = "0" + hex;
        if (!hex.isEmpty() && !Hex.isByteHex(hex)) throw new NumberFormatException("Invalid hex");
        return Hex.decode(hex);
    }

    public static String bytesToHex(byte[] bytes) { return bytes == null ? null : Hex.encode(bytes); }
    public static byte[] utf8ToArray(String str) { return str.getBytes(StandardCharsets.UTF_8); }
    public static String arrayToUtf8(byte[] arr) { return new String(arr, StandardCharsets.UTF_8); }
}
