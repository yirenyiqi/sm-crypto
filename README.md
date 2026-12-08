# sm-crypto

JDK 8 及以上可用的原生 Java 国密库。公开入口对照 npm 发布包 `sm-crypto@0.5.9`，包含 SM2 加解密与签名、SM3 摘要与 HMAC、SM4 ECB 与 CBC。运行时只依赖 JDK。Node.js 用于构建时的互操作测试。

相关实现可查看 [JS 版（JuneAndGreen/sm-crypto）](https://github.com/JuneAndGreen/sm-crypto) 和 [微信小程序版（wechat-miniprogram/sm-crypto）](https://github.com/wechat-miniprogram/sm-crypto)。

## Maven

```xml
<dependency>
    <groupId>top.yryq</groupId>
    <artifactId>sm-crypto</artifactId>
    <version>2.0.0</version>
</dependency>
```

从 GitHub Packages 获取时，在项目 POM 中声明仓库，并在 Maven `settings.xml` 中为同一 server id 配置有读取包权限的 GitHub 凭据。

```xml
<repositories>
    <repository>
        <id>github-sm-crypto</id>
        <url>https://maven.pkg.github.com/yirenyiqi/sm-crypto</url>
    </repository>
</repositories>
```

## 三版性能对比

2026-12-08 在同一台 Apple M4 Pro（macOS 27.2.1，arm64）上依次实测三个发布包。JS 版使用 `sm-crypto@0.5.9` 和 Node.js 24.14.0。微信小程序版 `miniprogram-sm-crypto@0.4.0` 分别在同一 Node.js 和微信开发者工具模拟器（基础库 3.18.1）中运行。Java 版使用 Maven Central 的 `top.yryq:sm-crypto:2.0.0` 和 JDK 21.0.5。模拟器计时在小程序逻辑层内完成，手机真机性能需单独测量。

![三个版本的单次调用耗时。上图比较 64 字节消息的四项 SM2 操作，下图比较 4 KiB 消息的摘要和 SM4-CBC；各点的精确数值见下表。](benchmarks/latency.png)

| 操作 | 输入 | JS · Node.js | 小程序包 · Node.js | 小程序 · 微信模拟器 | Java · JVM |
| --- | --- | ---: | ---: | ---: | ---: |
| SM2 加密 | 64 B | 9.66 ms | 9.20 ms | 8.55 ms | 2.02 ms |
| SM2 解密 | 64 B | 4.83 ms | 4.58 ms | 4.36 ms | 0.99 ms |
| SM2 签名 | 64 B | 4.90 ms | 4.71 ms | 4.44 ms | 1.03 ms |
| SM2 验签 | 64 B | 9.55 ms | 9.19 ms | 8.73 ms | 1.94 ms |
| SM3 摘要 | 4 KiB | 49.81 μs | 47.45 μs | 164.97 μs | 13.21 μs |
| HMAC-SM3 | 4 KiB | 63.31 μs | 52.34 μs | 177.87 μs | 14.17 μs |
| SM4-CBC 加密 | 4 KiB | 155.16 μs | 148.47 μs | 462.42 μs | 48.49 μs |
| SM4-CBC 解密 | 4 KiB | 230.04 μs | 223.14 μs | 407.39 μs | 109.33 μs |

各项均为单线程公开 API 调用。每项预热至少 1 秒，再测 7 轮，每轮至少 350 毫秒。表中为各轮平均单次耗时的中位数，图中横线为第 25–75 百分位。SM2 的解密和验签输入在计时前生成，签名显式启用杂凑并提供公钥，加密和签名均在计时内生成临时点。SM4 使用 CBC 与 PKCS#7，包含字符串与十六进制的编解码。同一小程序包在 Node.js 与微信模拟器上的 64 B SM2 加密分别为 9.20 ms 和 8.55 ms，而 4 KiB SM4-CBC 加密分别为 148.47 μs 和 462.42 μs。两类操作对运行环境的反应不同。

[复现命令与测试口径](benchmarks/README.md) · [查看逐轮原始数据（CSV）](benchmarks/samples.csv)

## SM2

```java
import top.yryq.smcrypto.sm2.Keypair;
import top.yryq.smcrypto.sm2.Sm2;
import java.util.Collections;

Keypair pair = Sm2.generateKeyPairHex();
String privateKey = pair.getPrivateKey();
String publicKey = pair.getPublicKey();
String compressed = Sm2.compressPublicKeyHex(publicKey);
boolean valid = Sm2.verifyPublicKey(compressed);
boolean same = Sm2.comparePublicKeyHex(publicKey, compressed);
String derived = Sm2.getPublicKeyFromPrivateKey(privateKey);

String encrypted = Sm2.doEncrypt("国密🧪", compressed);
String decrypted = Sm2.doDecrypt(encrypted, privateKey);
String binaryCipher = Sm2.doEncrypt(new byte[] {0, (byte) 255}, compressed, 0);
int[] binary = (int[]) Sm2.doDecrypt(binaryCipher, privateKey, 0,
        Collections.singletonMap("output", "array"));

String signature = Sm2.doSignature("国密🧪", privateKey);
boolean verified = Sm2.doVerifySignature("国密🧪", signature, publicKey);
```

默认密文是 `C1C3C2`（模式 1），模式 0 是 `C1C2C3`。C1 省略 `04` 前缀。默认签名使用 SM3 杂凑，身份串为 `1234567812345678`。验签历史的未杂凑签名时，显式传 `hash=false`。签名和验签接受与 JS 同名的 `der`、`hash` 和 `userId` 选项，签名还接受 `publicKey` 和 `pointPool`。点池使用可修改的列表，每次从末尾取出一个点。签名临时点只能使用一次。

```java
Map<String, Object> options = new HashMap<>();
options.put("der", true);
options.put("userId", "业务用户");
String derSignature = Sm2.doSignature("消息", privateKey, options);
boolean ok = Sm2.doVerifySignature("消息", derSignature, publicKey, options);
```

## SM3 和 SM4

```java
import top.yryq.smcrypto.sm3.Sm3;
import top.yryq.smcrypto.sm4.Sm4;
import java.util.*;

String digest = Sm3.sm3("abc");
String hmac = Sm3.sm3("abc", Collections.singletonMap("key", new byte[] {1, 2, 3}));

String key = "0123456789abcdeffedcba9876543210";
String cipher = Sm4.encrypt("消息", key);
String plain = Sm4.decrypt(cipher, key);

Map<String, Object> cbc = new HashMap<>();
cbc.put("mode", "cbc");
cbc.put("iv", "fedcba98765432100123456789abcdef");
cbc.put("output", "array");
int[] ciphertext = (int[]) Sm4.encrypt(new int[] {0, 128, 255}, key, cbc);
int[] plaintext = (int[]) Sm4.decrypt(ciphertext, key, cbc);
```

SM4 默认使用 ECB 和 `pkcs#7`，也接受 `pkcs#5`、`none`、字节数组密钥和 IV。SM3 传入选项对象时会按 HMAC 处理，须提供十六进制或字节数组密钥。

## 类型和构建

JS 字符串对应 Java `String`。字节输入接受 `byte[]`、`int[]`、数字 `List` 和 `ByteBuffer` 的剩余字节。`output="array"` 返回 `int[]`，元素范围为 0–255。JS 选项对象对应 `Map<String, ?>`。已有字符串方法也接受项目原有的 `SignatureOptions`、`Sm3Options`、`Sm4Options`。历史字符串重载保留 `throws ScriptException` 声明以兼容调用代码。

运行 Maven 单测与 npm 对照测试需要 Maven 3.9.x、JDK 8+ 和 Node.js 22。命令会按锁文件校验并安装 npm 参考包。

```sh
mvn -Pinterop clean verify
```

发布标签会先在 JDK 8、17、21 上运行对照测试，再部署到该仓库的 GitHub Packages。维护者在 Central Portal 验证 `top.yryq`、为 Maven 的 `central` server 配置发布 token 并准备 GPG 签名密钥后，可执行：

```sh
mvn -Pinterop,release,central clean deploy
```

方法签名、可选参数和对照测试范围见 [INTEROP.md](INTEROP.md)。
