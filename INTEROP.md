# 与 npm sm-crypto 0.5.9 互操作

基准包由 `interop/package-lock.json` 锁定版本及 SHA-512。npm 元数据的 `gitHead` 是 `a477ac0cf4eb8ebb2f71b811405b06d2ec23e1c1`。

| npm 公开方法 | Java 公开方法 | 输入和返回值 |
| --- | --- | --- |
| `sm2.generateKeyPairHex(...)` | `Sm2.generateKeyPairHex(...)` | 默认安全随机。支持数字文本及基数、二进制种子、位数及实现 `nextBytes` 的随机源、位数及素性置信参数及随机源。返回 `Keypair`。 |
| `sm2.getPublicKeyFromPrivateKey(d)` | `Sm2.getPublicKeyFromPrivateKey(d)` | 从私钥推导带 `04` 前缀的公钥 |
| `sm2.compressPublicKeyHex(p)` | `Sm2.compressPublicKeyHex(p)` | 十六进制公钥 → 压缩公钥 |
| `sm2.comparePublicKeyHex(p, q)` | `Sm2.comparePublicKeyHex(p, q)` | 比较两个点，返回布尔值 |
| `sm2.verifyPublicKey(p)` | `Sm2.verifyPublicKey(p)` | 校验编码和曲线方程，返回布尔值 |
| `sm2.getPoint()` | `Sm2.getPoint()` | 返回私钥、公钥和 `BigInteger` 类型的 `k`、`x1` |
| `sm2.doEncrypt(msg, p[, mode])` | `Sm2.doEncrypt(msg, p[, mode])` | 文本或字节 → 十六进制密文 |
| `sm2.doDecrypt(cipher, d[, mode[, options]])` | `Sm2.doDecrypt(cipher, d[, mode[, options]])` | 文本或无符号字节数组。C1 或 C3 校验失败返回对应的空值。 |
| `sm2.doSignature(msg, d[, options])` | `Sm2.doSignature(msg, d[, options])` | 默认 128 字符的 `r‖s`，`der=true` 返回 DER 十六进制串 |
| `sm2.doVerifySignature(msg, sig, p[, options])` | `Sm2.doVerifySignature(msg, sig, p[, options])` | 验签结果为布尔值 |
| `sm3(msg[, options])` | `Sm3.sm3(msg[, options])` | SM3 或 HMAC-SM3 的小写十六进制摘要 |
| `sm4.encrypt(msg, key[, options])` | `Sm4.encrypt(msg, key[, options])` | 返回十六进制密文或无符号字节数组 |
| `sm4.decrypt(cipher, key[, options])` | `Sm4.decrypt(cipher, key[, options])` | 返回文本或无符号字节数组 |

默认 SM2 密钥由 JDK `SecureRandom` 生成。自定义随机源可传 `SecureRandom` 或 `Sm2.RandomBytes`。JS 的大整数对应 Java `BigInteger`。普通调用各自生成临时密钥，独立运行会产生不同的 SM2 密文和签名。

## 可复现对照

```sh
mvn -Pinterop clean verify
```

`NpmInteropIT` 启动 Node.js 加载已发布的 npm 包。`interop/compare.cjs` 把相同的参数发给 Java 入口，逐项比较结果。SM2 加密测试捕获 JS 本轮实际生成的临时密钥，再把它传给 Java 包内的加密核心，比较整个密文。签名测试把同一临时点分别交给两边，比较原始签名、DER 编码和点池余量。另用独立随机数验证 Java 加密、JS 解密以及反向操作，并在两个方向签名和验签。

SM3 和 SM4 对照包括空输入、空格、中文、补充平面 Unicode、含高位字节的二进制数据、块边界、长 HMAC 密钥、两种分组模式、填充、字符串与数组输出。对于 SM2 无效密文、无效公钥、非规范签名，以及 SM3 和 SM4 的错误选项，也分别检查返回值或异常。

## 从历史 Java 版本升级

- 新坐标是 `top.yryq:sm-crypto:2.0.0`。将调用代码中原有的 `com.antherd.smcrypto` import 前缀替换为 `top.yryq.smcrypto`。

- 默认 SM2 签名包含用户身份及 SM3 杂凑。验签旧系统的数据时，请采用签名时实际使用的 `hash` 和 `userId`。
- `MODE_C1C2C3` 现为 0，`MODE_C1C3C2` 现为 1。Java 编译器会内联整数常量，升级后应重新编译调用方并确认原数据的布局。
- `Point.getK()` 和 `getX1()` 返回 `BigInteger`。直接使用旧脚本引擎类或 Nashorn 风格点对象的调用方应迁移到公开的原生方法。
- 填充选择、空消息和解密失败行为均以 npm 0.5.9 为准。SM4 关闭填充时只处理完整分组，调用方需要保留全部明文字节时，应先检查长度是 16 的倍数。
