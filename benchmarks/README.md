# 复现三版性能对比

从 Java 仓库根目录运行以下命令。需要 Node.js、npm、JDK 和 curl。发布的样本使用 Node.js 24.14.0 和 JDK 21.0.5。依赖和新生成的样本写入临时目录。

```sh
work_dir=$(mktemp -d)
npm install --prefix "$work_dir" --ignore-scripts --no-audit --no-fund \
  sm-crypto@0.5.9 miniprogram-sm-crypto@0.4.0 jsbn@1.1.0
curl -fsSL -o "$work_dir/sm-crypto.jar" \
  https://repo.maven.apache.org/maven2/top/yryq/sm-crypto/2.0.0/sm-crypto-2.0.0.jar
javac -cp "$work_dir/sm-crypto.jar" -d "$work_dir" benchmarks/Benchmark.java
export NODE_PATH="$work_dir/node_modules"
node benchmarks/run.cjs js > "$work_dir/js.csv"
java -Xms256m -Xmx256m -cp "$work_dir:$work_dir/sm-crypto.jar" \
  Benchmark benchmarks/fixtures.properties > "$work_dir/java.csv"
node benchmarks/run.cjs mini_node > "$work_dir/mini_node.csv"
```

三者调用库的公开 API。SM2 使用 64 字节 ASCII 消息和同一公开测试密钥对，密文布局为 C1C3C2，签名启用 SM3 杂凑、显式提供公钥，身份串为 `1234567812345678`，输出为原始 `r‖s`。每次加密和签名都由该库重新生成临时点，解密和验签使用同一份预先生成的密文和签名。SM3、HMAC-SM3 和 SM4 使用 4 KiB ASCII 消息，SM4 采用 CBC 和 PKCS#7，密文为十六进制字符串。计时包含公开 API 内部的编解码和密钥扩展。

开始计时前，程序检查 SM2 双向操作、固定签名和密文，核对 SM3、HMAC-SM3 及 SM4-CBC 的已知结果。对称算法和摘要的基准值由 Node.js 内置 crypto/OpenSSL 独立生成。每个操作预热至少 1 秒，再采样 7 轮，每轮至少 350 毫秒。SM2 每 4 次读取时钟，其余操作每 16 次读取时钟，通过累加返回值的首字符或布尔值消费结果。每轮平均耗时为 `elapsed_ms / count`。表格报告这 7 个均值的中位数，图中区间使用包含端点的线性插值得到第 25 和 75 百分位。

## 在微信开发者工具模拟器运行

使用有该小程序开发权限的 AppID 登录微信开发者工具，并开启 CLI 服务。将项目模板复制至临时目录，在复制出的 `project.config.json` 填入自己的 AppID。模板指定本次测量的基础库 3.18.1。

```sh
cp -R benchmarks/wechat "$work_dir/wechat"
cp benchmarks/workload.js "$work_dir/wechat/workload.js"
# 编辑 "$work_dir/wechat/project.config.json" 中的 appid，再继续执行。
npm install --prefix "$work_dir/wechat" --ignore-scripts --no-audit --no-fund
npm install --prefix "$work_dir/automation" --ignore-scripts --no-audit --no-fund miniprogram-automator@0.13.0
wechat_cli=/Applications/wechatwebdevtools.app/Contents/MacOS/cli
"$wechat_cli" build-npm --project "$work_dir/wechat"
"$wechat_cli" auto --project "$work_dir/wechat" --auto-port 19462 --trust-project
NODE_PATH="$work_dir/automation/node_modules" node benchmarks/run.cjs mini ws://127.0.0.1:19462 > "$work_dir/mini.csv"
```

`miniprogram-automator` 将测试传入 AppService，使用小程序实际构建的 npm 包与 `wx.getPerformance().now()` 计时。只有每轮结束后的样本经自动化连接传回，测量时间包含算法调用，不包含桌面端与模拟器之间的通信。

## 从样本生成图表

仓库中的 [samples.csv](samples.csv) 保存了本次运行每轮的操作数、总耗时和结果校验和。使用 Python 3、Matplotlib 和一款简体中文字体（如 Noto Sans CJK SC）可以重新生成图和 Markdown 表格：

```sh
python3 benchmarks/plot.py
```

如需用自己的样本作图，在临时目录合并 CSV，再从该目录运行绘图脚本：

```sh
printf '%s\n' 'runtime,operation,round,count,elapsed_ms,checksum' > "$work_dir/samples.csv"
cat "$work_dir/js.csv" "$work_dir/mini_node.csv" "$work_dir/mini.csv" "$work_dir/java.csv" >> "$work_dir/samples.csv"
cp benchmarks/plot.py "$work_dir/plot.py"
python3 "$work_dir/plot.py"
```
