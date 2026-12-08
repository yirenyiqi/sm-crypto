import top.yryq.smcrypto.sm2.Sm2;
import top.yryq.smcrypto.sm3.Sm3;
import top.yryq.smcrypto.sm4.Sm4;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.Callable;

public class Benchmark {
    private static String message(int repeats) {
        return String.join("", Collections.nCopies(repeats, "0123456789abcdef"));
    }

    private static void sample(String name, Callable<Object> operation, int durationMs, int batch, int round)
            throws Exception {
        long count = 0, checksum = 0, elapsed;
        long start = System.nanoTime();
        do {
            for (int i = 0; i < batch; i++) {
                Object value = operation.call();
                checksum += value instanceof String ? ((String) value).charAt(0) : (Boolean.TRUE.equals(value) ? 1 : 0);
            }
            count += batch;
            elapsed = System.nanoTime() - start;
        } while (elapsed < durationMs * 1_000_000L);
        if (round > 0) {
            System.out.printf(Locale.ROOT, "java,%s,%d,%d,%.6f,%d%n",
                    name, round, count, elapsed / 1_000_000.0, checksum);
        }
    }

    public static void main(String[] args) throws Exception {
        Properties f = new Properties();
        try (InputStream stream = Files.newInputStream(Paths.get(args[0]))) {
            f.load(stream);
        }
        String pub = f.getProperty("publicKey"), priv = f.getProperty("privateKey"), key = f.getProperty("key");
        String shortMsg = message(4), bulk = message(256);
        String sm2Cipher = f.getProperty("sm2Cipher"), signature = f.getProperty("signature");
        Map<String, Object> signing = new LinkedHashMap<>();
        signing.put("hash", true);
        signing.put("publicKey", pub);
        signing.put("der", false);
        signing.put("userId", "1234567812345678");
        Map<String, Object> hmac = Collections.singletonMap("key", key);
        Map<String, Object> cbc = new LinkedHashMap<>();
        cbc.put("mode", "cbc");
        cbc.put("iv", f.getProperty("iv"));
        cbc.put("padding", "pkcs#7");
        String cipher = (String) Sm4.encrypt(bulk, key, cbc);

        Map<String, Callable<Object>> cases = new LinkedHashMap<>();
        cases.put("sm2_encrypt", () -> Sm2.doEncrypt(shortMsg, pub, 1));
        cases.put("sm2_decrypt", () -> Sm2.doDecrypt(sm2Cipher, priv, 1));
        cases.put("sm2_sign", () -> Sm2.doSignature(shortMsg, priv, signing));
        cases.put("sm2_verify", () -> Sm2.doVerifySignature(shortMsg, signature, pub, signing));
        cases.put("sm3", () -> Sm3.sm3(bulk));
        cases.put("hmac_sm3", () -> Sm3.sm3(bulk, hmac));
        cases.put("sm4_encrypt", () -> Sm4.encrypt(bulk, key, cbc));
        cases.put("sm4_decrypt", () -> Sm4.decrypt(cipher, key, cbc));
        if (!shortMsg.equals(cases.get("sm2_decrypt").call()) || !Boolean.TRUE.equals(cases.get("sm2_verify").call())
                || !shortMsg.equals(Sm2.doDecrypt((String) cases.get("sm2_encrypt").call(), priv, 1))
                || !Sm2.doVerifySignature(shortMsg, (String) cases.get("sm2_sign").call(), pub, signing)
                || !f.getProperty("digest").equals(cases.get("sm3").call())
                || !f.getProperty("hmac").equals(cases.get("hmac_sm3").call())
                || !f.getProperty("cipherDigest").equals(Sm3.sm3(cipher)) || !bulk.equals(cases.get("sm4_decrypt").call())) {
            throw new AssertionError("Benchmark fixture check failed");
        }
        for (Map.Entry<String, Callable<Object>> entry : cases.entrySet()) {
            String name = entry.getKey();
            int batch = name.startsWith("sm2_") ? 4 : 16;
            sample(name, entry.getValue(), 1000, batch, 0);
            for (int round = 1; round <= 7; round++) {
                sample(name, entry.getValue(), 350, batch, round);
            }
        }
    }
}
