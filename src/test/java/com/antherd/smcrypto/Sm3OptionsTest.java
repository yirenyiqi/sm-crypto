package com.antherd.smcrypto;

import com.antherd.smcrypto.sm3.Sm3;
import com.antherd.smcrypto.sm3.Sm3Options;
import org.junit.Test;

import javax.script.ScriptException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

public class Sm3OptionsTest {

    @Test
    public void testSm3WithoutOptions() throws ScriptException {
        String msg = "abc";
        String hashData = Sm3.sm3(msg);
        System.out.println("SM3(abc): " + hashData);
        assertNotNull(hashData);
        assertEquals("66c7f0f462eeedd9d1f2d46bdc10e4e24167c4875cf2f7a2297da02b8f4ba8e0", hashData);
    }

    @Test
    public void testSm3WithOptions() throws ScriptException {
        String msg = "abc";

        // 与 npm 版相同，传入 key 即启用 HMAC。
        Sm3Options options = new Sm3Options();
        options.setKey("010203");

        String hashData = Sm3.sm3(msg, options);
        System.out.println("SM3(abc) with options: " + hashData);
        assertNotNull(hashData);

        assertEquals("880c36f8afac05292b3f687e443d78472e08ede18287df4a29574be048b99278", hashData);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testSm3WithEmptyOptions() throws ScriptException {
        Sm3.sm3("abc", new Sm3Options());
    }
}
