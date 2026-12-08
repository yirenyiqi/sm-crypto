package com.antherd.smcrypto.sm2;

import java.math.BigInteger;

/** The ephemeral key pair and affine x coordinate returned by sm2.getPoint(). */
public class Point extends Keypair {
    private BigInteger k;
    private BigInteger x1;

    public Point() {}

    public Point(String privateKey, String publicKey, BigInteger k, BigInteger x1) {
        super(privateKey, publicKey);
        this.k = k;
        this.x1 = x1;
    }

    public BigInteger getK() { return k; }
    public BigInteger getX1() { return x1; }
    public void setK(BigInteger k) { this.k = k; }
    public void setX1(BigInteger x1) { this.x1 = x1; }
}
