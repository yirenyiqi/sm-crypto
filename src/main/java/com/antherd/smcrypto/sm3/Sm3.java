package com.antherd.smcrypto.sm3;

import com.antherd.smcrypto.core.Bytes;
import com.antherd.smcrypto.core.Hex;
import com.antherd.smcrypto.core.SM3Digest;

import java.util.Map;
import javax.script.ScriptException;

/** The callable sm3(input[, options]) export. */
public class Sm3 {
    public static String sm3(Object input) {
        return Hex.encode(new SM3Digest().digest(Bytes.message(input, false)));
    }

    public static String sm3(Object input, Object options) {
        if (options == null) return sm3(input);
        Object mode;
        Object key;
        if (options instanceof Sm3Options) {
            Sm3Options bean = (Sm3Options) options;
            mode = bean.getMode();
            key = bean.getKey();
        } else {
            Map<?, ?> map = (Map<?, ?>) options;
            mode = map.get("mode");
            key = map.get("key");
        }
        if (mode != null && !"".equals(mode) && !"hmac".equals(mode)) throw new IllegalArgumentException("invalid mode");
        if (key == null || "".equals(key)) throw new IllegalArgumentException("invalid key");
        return Hex.encode(SM3Digest.hmac(Bytes.message(input, false), Bytes.hexOrArray(key, true)));
    }

    public static String sm3(String msg) throws ScriptException { return sm3((Object) msg); }

    public static String sm3(String msg, Sm3Options options) throws ScriptException {
        return sm3((Object) msg, options);
    }
}
