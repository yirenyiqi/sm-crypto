package com.antherd.smcrypto.sm2;

import com.antherd.smcrypto.core.Bytes;
import com.antherd.smcrypto.core.ECCurve;
import com.antherd.smcrypto.core.SM2Engine;
import com.antherd.smcrypto.core.SM2KeyPair;
import com.antherd.smcrypto.core.SM2Signature;

import javax.script.ScriptException;
import java.math.BigInteger;
import java.security.SecureRandom;
import java.util.Deque;
import java.util.List;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Map;
import java.util.Queue;

public class Sm2 {
    public static final int MODE_C1C2C3 = 0;
    public static final int MODE_C1C3C2 = 1;

    /** Java equivalent of the npm nextBytes(array) interface. */
    @FunctionalInterface
    public interface RandomBytes { void nextBytes(byte[] array); }

    public static Keypair generateKeyPairHex() throws ScriptException { return keypair(SM2KeyPair.generateKeyPair()); }

    public static Keypair generateKeyPairHex(String value) throws ScriptException {
        return generateKeyPairHex(value, 10);
    }

    public static Keypair generateKeyPairHex(String value, int radix) throws ScriptException {
        if (value == null || value.isEmpty()) return generateKeyPairHex();
        return keypair(SM2KeyPair.fromSeed(new BigInteger(value, radix)));
    }

    public static Keypair generateKeyPairHex(Object bytes) {
        byte[] seed = Bytes.array(bytes);
        return keypair(SM2KeyPair.fromSeed(seed.length == 0 ? BigInteger.ZERO : new BigInteger(seed)));
    }

    public static Keypair generateKeyPairHex(int bits, RandomBytes random) {
        if (bits == 0) return keypair(SM2KeyPair.generateKeyPair());
        return keypair(SM2KeyPair.fromSeed(randomInteger(bits, random)));
    }

    public static Keypair generateKeyPairHex(int bits, SecureRandom random) {
        return generateKeyPairHex(bits, random::nextBytes);
    }

    public static Keypair generateKeyPairHex(int bits, int certainty, RandomBytes random) {
        if (bits == 0) return keypair(SM2KeyPair.generateKeyPair());
        if (bits < 2) return keypair(SM2KeyPair.fromSeed(BigInteger.ONE));
        BigInteger value = randomInteger(bits, random).setBit(bits - 1).setBit(0);
        while (!jsbnProbablePrime(value, certainty)) {
            value = value.add(BigInteger.valueOf(2));
            if (value.bitLength() > bits) value = value.subtract(BigInteger.ONE.shiftLeft(bits - 1));
        }
        return keypair(SM2KeyPair.fromSeed(value));
    }

    public static Keypair generateKeyPairHex(int bits, int certainty, SecureRandom random) {
        return generateKeyPairHex(bits, certainty, random::nextBytes);
    }

    // jsbn tries all primes up to 997 before choosing Miller-Rabin witnesses from that same table.
    private static class PrimeTest {
        static final List<BigInteger> SMALL = smallPrimes();
        static final SecureRandom RANDOM = new SecureRandom();

        private static List<BigInteger> smallPrimes() {
            List<BigInteger> primes = new ArrayList<>();
            boolean[] composite = new boolean[998];
            for (int i = 2; i < composite.length; i++) {
                if (composite[i]) continue;
                primes.add(BigInteger.valueOf(i));
                for (int j = i * i; j < composite.length; j += i) composite[j] = true;
            }
            return primes;
        }
    }

    private static boolean jsbnProbablePrime(BigInteger candidate, int certainty) {
        for (BigInteger prime : PrimeTest.SMALL) {
            if (candidate.equals(prime)) return true;
            if (candidate.mod(prime).signum() == 0) return false;
        }
        BigInteger minusOne = candidate.subtract(BigInteger.ONE);
        int shifts = minusOne.getLowestSetBit();
        BigInteger odd = minusOne.shiftRight(shifts);
        int rounds = Math.min((certainty + 1) >> 1, PrimeTest.SMALL.size());
        for (int i = 0; i < rounds; i++) {
            BigInteger base = PrimeTest.SMALL.get(PrimeTest.RANDOM.nextInt(PrimeTest.SMALL.size()));
            BigInteger y = base.modPow(odd, candidate);
            if (y.equals(BigInteger.ONE)) continue;
            for (int j = 1; j < shifts && !y.equals(minusOne); j++) y = y.multiply(y).mod(candidate);
            if (!y.equals(minusOne)) return false;
        }
        return true;
    }

    private static BigInteger randomInteger(int bits, RandomBytes random) {
        if (bits < 0) throw new IllegalArgumentException("Negative bit length");
        byte[] bytes = new byte[bits / 8 + 1];
        random.nextBytes(bytes);
        bytes[0] &= (byte) ((1 << (bits % 8)) - 1);
        return new BigInteger(1, bytes);
    }

    private static Keypair keypair(SM2KeyPair pair) {
        return new Keypair(pair.getPrivateKey(), pair.getPublicKey());
    }

    public static String getPublicKeyFromPrivateKey(String privateKey) {
        return SM2KeyPair.getPublicKeyFromPrivate(privateKey);
    }

    public static String compressPublicKeyHex(String key) {
        if (key == null || key.length() != 130) throw new IllegalArgumentException("Invalid public key to compress");
        // The npm function preserves the original case of x and uses only the parity of y.
        int last = 0;
        for (int i = key.length() - 1; i >= 66; i--) {
            char c = key.charAt(i);
            int digit = c < 128 ? Character.digit(c, 36) : -1;
            if (digit >= 0) {
                last = digit;
                break;
            }
        }
        return ((last & 1) == 0 ? "02" : "03") + key.substring(2, 66);
    }

    public static boolean verifyPublicKey(String publicKey) { return SM2KeyPair.verifyPublicKey(publicKey); }

    public static boolean comparePublicKeyHex(String first, String second) {
        if (!verifyPublicKey(first) || !verifyPublicKey(second)) return false;
        ECCurve curve = SM2KeyPair.SM2Params.getCurve();
        return curve.decodePoint(first).equals(curve.decodePoint(second));
    }

    public static Point getPoint() { return SM2Signature.newPoint(); }

    public static String doEncrypt(Object msg, String key, int mode) {
        return SM2Engine.encrypt(Bytes.message(msg, true), key, mode);
    }

    public static String doEncrypt(Object msg, String key) { return doEncrypt(msg, key, MODE_C1C3C2); }

    public static String doEncrypt(String msg, String key, int mode) throws ScriptException { return doEncrypt((Object) msg, key, mode); }

    public static String doEncrypt(String msg, String key) throws ScriptException { return doEncrypt((Object) msg, key); }

    public static Object doDecrypt(String data, String key, int mode, Map<String, ?> options) {
        byte[] bytes = SM2Engine.decryptToBytes(data, key, mode);
        return options != null && "array".equals(options.get("output")) ? Bytes.unsigned(bytes) : Bytes.strictUtf8(bytes);
    }

    public static String doDecrypt(String data, String key, int mode) throws ScriptException {
        return (String) doDecrypt(data, key, mode, null);
    }

    public static String doDecrypt(String data, String key) throws ScriptException {
        return doDecrypt(data, key, MODE_C1C3C2);
    }

    public static String doSignature(Object msg, String key) { return doSignature(msg, key, null); }

    public static String doSignature(Object msg, String key, Object options) {
        SignatureOptions opts = SignatureOptions.from(options);
        Object pool = options instanceof Map ? ((Map<?, ?>) options).get("pointPool") : opts.getPointPool();
        return SM2Signature.signBytes(Bytes.message(msg, true), key, opts.getPublicKey(), opts.getUserId(),
                opts.isHash(), opts.isDer(), () -> popPoint(pool));
    }

    private static Point popPoint(Object pool) {
        Object point = null;
        if (pool != null) {
            synchronized (pool) {
                if (pool instanceof Deque) {
                    point = ((Deque<?>) pool).pollLast();
                } else if (pool instanceof List) {
                    List<?> list = (List<?>) pool;
                    if (!list.isEmpty()) point = list.remove(list.size() - 1);
                } else {
                    Iterator<?> tail = ((Queue<?>) pool).iterator();
                    while (tail.hasNext()) point = tail.next();
                    if (point != null) tail.remove();
                }
            }
        }
        if (point == null) return getPoint();
        if (point instanceof Point) return (Point) point;
        Map<?, ?> map = (Map<?, ?>) point;
        return new Point((String) map.get("privateKey"), (String) map.get("publicKey"),
                (BigInteger) map.get("k"), (BigInteger) map.get("x1"));
    }

    public static String doSignature(String msg, String key) throws ScriptException { return doSignature((Object) msg, key); }

    public static String doSignature(String msg, String key, SignatureOptions opts) throws ScriptException {
        return doSignature((Object) msg, key, opts);
    }

    public static boolean doVerifySignature(Object msg, String signature, String key) {
        return doVerifySignature(msg, signature, key, null);
    }

    public static boolean doVerifySignature(Object msg, String signature, String key, Object options) {
        if (!verifyPublicKey(key)) return false;
        SignatureOptions opts = SignatureOptions.from(options);
        return SM2Signature.verifyBytes(Bytes.message(msg, true), signature, key, opts.getUserId(), opts.isHash(), opts.isDer());
    }

    public static boolean doVerifySignature(String msg, String signature, String key) throws ScriptException {
        return doVerifySignature((Object) msg, signature, key);
    }

    public static boolean doVerifySignature(String msg, String signature, String key, SignatureOptions opts) throws ScriptException {
        return doVerifySignature((Object) msg, signature, key, opts);
    }
}
