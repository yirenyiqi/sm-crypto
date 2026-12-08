## 2.0.0

Maven 坐标为 `top.yryq:sm-crypto:2.0.0`，Java 包前缀为 `top.yryq.smcrypto`。

- 原生 Java 8 实现 npm `sm-crypto@0.5.9` 的全部公开 SM2、SM3、SM4 方法。
- 支持二进制输入、无符号数组输出、HMAC-SM3、SM2 DER 和签名点池。SM2 默认执行 SM3 杂凑。
- 校正模式常量，移除脚本引擎及内嵌 JS，并加入锁定 npm 版本的双向对照测试。升级说明见 [INTEROP.md](INTEROP.md)。

## 0.3.2.1
* 兼容高版本JDK，提示添加 nashorn-core 依赖
## 0.3.2
* 基于[sm-crypto js版本](https://github.com/antherd/sm-crypto-js) 封装。sm-crypto js 版本号 [0.3.2]
