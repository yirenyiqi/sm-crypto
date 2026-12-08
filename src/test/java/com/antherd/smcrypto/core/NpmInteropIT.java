package com.antherd.smcrypto.core;

import com.antherd.smcrypto.sm2.*;
import com.antherd.smcrypto.sm3.Sm3;
import com.antherd.smcrypto.sm4.Sm4;
import com.google.gson.*;
import org.junit.Test;

import java.io.*;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.junit.Assert.*;

/** The reference process generates cases, calls these Java entry points and compares the results. */
public class NpmInteropIT {
    private final Gson json = new Gson();

    @Test(timeout = 180000)
    public void compareWithPublishedNpmPackage() throws Exception {
        Process node = new ProcessBuilder("node", "interop/compare.cjs").redirectError(ProcessBuilder.Redirect.INHERIT).start();
        try (BufferedReader fromNode = new BufferedReader(new InputStreamReader(node.getInputStream(), StandardCharsets.UTF_8));
             Writer toNode = new OutputStreamWriter(node.getOutputStream(), StandardCharsets.UTF_8)) {
            String line;
            boolean complete = false;
            while ((line = fromNode.readLine()) != null) {
                JsonObject req = JsonParser.parseString(line).getAsJsonObject();
                if (req.has("complete")) {
                    complete = req.get("complete").getAsBoolean();
                    break;
                }
                Map<String, Object> response = new HashMap<>();
                try {
                    Object result = dispatch(req.get("op").getAsString(), req.getAsJsonArray("args"));
                    response.put("value", result);
                } catch (RuntimeException e) {
                    response.put("error", e.getMessage());
                }
                toNode.write(json.toJson(response));
                toNode.write('\n');
                toNode.flush();
            }
            assertEquals("Node reference process exit code", 0, node.waitFor());
            assertTrue("Node reached the final assertion", complete);
        } finally {
            node.destroyForcibly();
        }
    }

    private Object value(JsonElement el) {
        if (el.isJsonNull()) return null;
        if (el.isJsonPrimitive()) {
            JsonPrimitive primitive = el.getAsJsonPrimitive();
            if (primitive.isString()) return primitive.getAsString();
            if (primitive.isBoolean()) return primitive.getAsBoolean();
            return primitive.getAsInt();
        }
        if (el.isJsonArray()) {
            List<Object> list = new ArrayList<>();
            for (JsonElement item : el.getAsJsonArray()) list.add(value(item));
            return list;
        }
        JsonObject obj = el.getAsJsonObject();
        if (obj.has("byteType")) {
            byte[] bytes = Hex.decode(obj.get("hex").getAsString());
            switch (obj.get("byteType").getAsString()) {
                case "bytes": return bytes;
                case "buffer": return ByteBuffer.wrap(bytes);
                case "ints": return Bytes.unsigned(bytes);
                default: throw new AssertionError("unknown byte representation");
            }
        }
        Map<String, Object> map = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : obj.entrySet()) map.put(entry.getKey(), value(entry.getValue()));
        if (map.containsKey("k") && map.containsKey("x1")) {
            map.put("k", new BigInteger((String) map.get("k"), 16));
            map.put("x1", new BigInteger((String) map.get("x1"), 16));
        }
        return map;
    }

    @SuppressWarnings("unchecked")
    private Object dispatch(String op, JsonArray args) throws Exception {
        Object[] a = new Object[args.size()];
        for (int i = 0; i < a.length; i++) a[i] = value(args.get(i));
        switch (op) {
            case "generateKeyPairHex":
                if (a.length == 0) return Sm2.generateKeyPairHex();
                if (a[0] instanceof String) return a.length == 1 ? Sm2.generateKeyPairHex((String) a[0])
                        : Sm2.generateKeyPairHex((String) a[0], (int) a[1]);
                if (!(a[0] instanceof Integer)) return Sm2.generateKeyPairHex(a[0]);
                // Shared test-only byte stream for jsbn's (bits, rng) and (bits, certainty, rng).
                Sm2.RandomBytes stream = bytes -> {
                    for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) (211 + i * 19);
                };
                return a.length == 2 ? Sm2.generateKeyPairHex((int) a[0], stream)
                        : Sm2.generateKeyPairHex((int) a[0], (int) a[1], stream);
            case "getPoint":
                Point point = Sm2.getPoint();
                Map<String, String> result = new HashMap<>();
                result.put("privateKey", point.getPrivateKey());
                result.put("publicKey", point.getPublicKey());
                result.put("k", point.getK().toString(16));
                result.put("x1", point.getX1().toString(16));
                return result;
            case "getPublicKeyFromPrivateKey": return Sm2.getPublicKeyFromPrivateKey((String) a[0]);
            case "verifyPublicKey": return Sm2.verifyPublicKey((String) a[0]);
            case "comparePublicKeyHex": return Sm2.comparePublicKeyHex((String) a[0], (String) a[1]);
            case "compressPublicKeyHex": return Sm2.compressPublicKeyHex((String) a[0]);
            case "doEncrypt": return a.length == 2 ? Sm2.doEncrypt(a[0], (String) a[1])
                    : Sm2.doEncrypt(a[0], (String) a[1], (int) a[2]);
            case "encryptWithEphemeral":
                String d = (String) a[3];
                return SM2Engine.encrypt(Bytes.message(a[0], true), (String) a[1], (int) a[2],
                        () -> new SM2KeyPair(d, Sm2.getPublicKeyFromPrivateKey(d)));
            case "doDecrypt":
                if (a.length == 2) return Sm2.doDecrypt((String) a[0], (String) a[1]);
                if (a.length == 3) return Sm2.doDecrypt((String) a[0], (String) a[1], (int) a[2]);
                return Sm2.doDecrypt((String) a[0], (String) a[1], (int) a[2], (Map<String, ?>) a[3]);
            case "doSignature": return a.length == 2 ? Sm2.doSignature(a[0], (String) a[1])
                    : Sm2.doSignature(a[0], (String) a[1], a[2]);
            case "signAndCount": {
                Map<?, ?> options = (Map<?, ?>) a[2];
                String signature = Sm2.doSignature(a[0], (String) a[1], options);
                return Arrays.asList(signature, ((List<?>) options.get("pointPool")).size());
            }
            case "doVerifySignature": return a.length == 3 ? Sm2.doVerifySignature(a[0], (String) a[1], (String) a[2])
                    : Sm2.doVerifySignature(a[0], (String) a[1], (String) a[2], a[3]);
            case "sm3": return a.length == 1 ? Sm3.sm3(a[0]) : Sm3.sm3(a[0], a[1]);
            case "encrypt": return a.length == 2 ? Sm4.encrypt(a[0], a[1]) : Sm4.encrypt(a[0], a[1], a[2]);
            case "decrypt": return a.length == 2 ? Sm4.decrypt(a[0], a[1]) : Sm4.decrypt(a[0], a[1], a[2]);
            default: throw new AssertionError(op);
        }
    }
}
