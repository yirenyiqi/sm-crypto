package com.antherd.smcrypto.core;

import com.antherd.smcrypto.sm2.Point;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.function.Supplier;

public class SM2Signature {
    private static final BigInteger N = SM2KeyPair.SM2Params.N;
    private static final String DEFAULT_USER_ID = "1234567812345678";

    public static String sign(String message, String privateKeyHex) {
        return sign(message, privateKeyHex, null, DEFAULT_USER_ID, false);
    }

    public static String sign(String message, String privateKeyHex, String publicKeyHex, String userId, boolean hash) {
        return signBytes(Bytes.message(message, true), privateKeyHex, publicKeyHex, userId, hash);
    }

    public static String signBytes(byte[] message, String privateKeyHex, String publicKeyHex, String userId, boolean hash) {
        return signBytes(message, privateKeyHex, publicKeyHex, userId, hash, false, SM2Signature::newPoint);
    }

    public static Point newPoint() {
        SM2KeyPair pair = SM2KeyPair.generateKeyPair();
        return new Point(pair.getPrivateKey(), pair.getPublicKey(), new BigInteger(pair.getPrivateKey(), 16),
                new BigInteger(pair.getPublicKey().substring(2, 66), 16));
    }

    public static String signBytes(byte[] message, String privateKeyHex, String publicKeyHex, String userId,
                                   boolean hash, boolean der, Supplier<Point> points) {
        BigInteger d = new BigInteger(privateKeyHex, 16);
        if (hash && (publicKeyHex == null || publicKeyHex.isEmpty())) {
            publicKeyHex = SM2KeyPair.getPublicKeyFromPrivate(privateKeyHex);
        }
        BigInteger e = representative(message, publicKeyHex, userId, hash);
        BigInteger inverse = d.add(BigInteger.ONE).modInverse(N);
        while (true) {
            Point point = points.get();
            BigInteger k = point.getK();
            BigInteger r = e.add(point.getX1()).mod(N);
            if (r.signum() == 0 || r.add(k).equals(N)) continue;
            BigInteger s = inverse.multiply(k.subtract(r.multiply(d))).mod(N);
            if (s.signum() != 0) return der ? encodeDer(r, s) : fixed(r) + fixed(s);
        }
    }

    public static boolean verify(String message, String signature, String key) {
        return verify(message, signature, key, DEFAULT_USER_ID, false);
    }

    public static boolean verify(String message, String signature, String key, String userId, boolean hash) {
        return verifyBytes(Bytes.message(message, true), signature, key, userId, hash);
    }

    public static boolean verifyBytes(byte[] message, String signature, String key, String userId, boolean hash) {
        return verifyBytes(message, signature, key, userId, hash, false);
    }

    public static boolean verifyBytes(byte[] message, String signature, String key, String userId,
                                      boolean hash, boolean der) {
        if (!SM2KeyPair.verifyPublicKey(key) || !Hex.isByteHex(signature)) return false;
        BigInteger r, s;
        if (der) {
            BigInteger[] pair = decodeDer(signature);
            if (pair == null) return false;
            r = pair[0];
            s = pair[1];
        } else {
            if (signature.length() != 128) return false;
            r = new BigInteger(signature.substring(0, 64), 16);
            s = new BigInteger(signature.substring(64), 16);
        }
        if (r.signum() <= 0 || r.compareTo(N) >= 0 || s.signum() <= 0 || s.compareTo(N) >= 0) return false;
        BigInteger t = r.add(s).mod(N);
        if (t.signum() == 0) return false;
        ECPoint pub = SM2KeyPair.SM2Params.getCurve().decodePoint(key);
        ECPoint result = SM2KeyPair.SM2Params.getG().multiply(s).add(pub.multiply(t));
        if (result.isInfinity()) return false;
        BigInteger e = representative(message, key, userId, hash);
        return e.add(result.getX().toBigInteger()).mod(N).equals(r);
    }

    private static BigInteger representative(byte[] message, String key, String userId, boolean hash) {
        if (!hash) return new BigInteger(1, message);
        byte[] id = Bytes.message(userId == null ? DEFAULT_USER_ID : userId, true);
        String xy;
        if (key.length() == 128) {
            xy = key;
        } else {
            ECPoint p = SM2KeyPair.SM2Params.getCurve().decodePoint(key);
            if (p == null || p.isInfinity()) throw new IllegalArgumentException("Invalid public key");
            xy = fixed(p.getX().toBigInteger()) + fixed(p.getY().toBigInteger());
        }
        String params = fixed(SM2KeyPair.SM2Params.A) + fixed(SM2KeyPair.SM2Params.B)
                + fixed(SM2KeyPair.SM2Params.GX) + fixed(SM2KeyPair.SM2Params.GY);
        String entl = Hex.leftPad(Integer.toHexString((id.length * 8) & 65535), 4);
        SM3Digest digest = new SM3Digest();
        byte[] z = digest.digest(Hex.decode(entl + Hex.encode(id) + params + xy));
        byte[] combined = Arrays.copyOf(z, z.length + message.length);
        System.arraycopy(message, 0, combined, z.length, message.length);
        return new BigInteger(1, digest.digest(combined));
    }

    private static String fixed(BigInteger n) { return Hex.leftPad(n.toString(16), 64); }

    private static String encodeDer(BigInteger r, BigInteger s) {
        String body = integerDer(r) + integerDer(s);
        return "30" + Hex.leftPad(Integer.toHexString(body.length() / 2), 2) + body;
    }

    private static String integerDer(BigInteger value) {
        byte[] bytes = value.toByteArray();
        return "02" + Hex.leftPad(Integer.toHexString(bytes.length), 2) + Hex.encode(bytes);
    }

    private static BigInteger[] decodeDer(String signature) {
        // Two positive scalars, each at most 32 bytes plus a sign byte. All lengths use short form.
        if (signature.length() < 16 || signature.length() > 144) return null;
        byte[] bytes = Hex.decode(signature);
        if (bytes[0] != 0x30 || bytes[1] != bytes.length - 2) return null;
        BigInteger[] pair = new BigInteger[2];
        int pos = 2;
        for (int i = 0; i < pair.length; i++) {
            if (pos + 2 > bytes.length || bytes[pos++] != 2) return null;
            int size = bytes[pos++] & 255;
            if (size < 1 || size > 33 || pos + size > bytes.length || bytes[pos] < 0) return null;
            if (size > 1 && bytes[pos] == 0 && bytes[pos + 1] >= 0) return null;
            pair[i] = new BigInteger(Arrays.copyOfRange(bytes, pos, pos + size));
            pos += size;
        }
        return pos == bytes.length ? pair : null;
    }
}
