"""Plot the measured batch latencies from samples.csv and print a Markdown table."""
import csv
from pathlib import Path
from statistics import median, quantiles

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
from matplotlib import font_manager, ticker

root = Path(__file__).resolve().parent
operations = {
    "sm2_encrypt": "SM2 加密", "sm2_decrypt": "SM2 解密", "sm2_sign": "SM2 签名", "sm2_verify": "SM2 验签",
    "sm3": "SM3 摘要", "hmac_sm3": "HMAC-SM3", "sm4_encrypt": "SM4-CBC 加密", "sm4_decrypt": "SM4-CBC 解密",
}
styles = {
    "js": ("JS · Node.js", "#14627C", "o"),
    "mini_node": ("小程序包 · Node.js", "#AB5520", "s"),
    "mini": ("小程序 · 微信模拟器", "#84458B", "D"),
    "java": ("Java · JVM", "#397338", "^"),
}
samples = {}
with (root / "samples.csv").open() as source:
    for row in csv.DictReader(source):
        key = (row["runtime"], row["operation"])
        bucket = samples.setdefault(key, {})
        n = int(row["round"])
        assert n not in bucket and int(row["count"]) > 0 and int(row["checksum"]) > 0
        bucket[n] = float(row["elapsed_ms"]) / int(row["count"])
runtimes = [name for name in styles if any(key[0] == name for key in samples)]
assert all(set(samples[name, op]) == set(range(1, 8)) for name in runtimes for op in operations)

for candidate in ("PingFang SC", "Heiti SC", "Noto Sans CJK SC", "Microsoft YaHei"):
    if any(f.name == candidate for f in font_manager.fontManager.ttflist):
        plt.rcParams["font.family"] = [candidate, "DejaVu Sans"]
        break
else:
    raise SystemExit("Install a Simplified Chinese font such as Noto Sans CJK SC.")
plt.rcParams.update({"font.size": 12, "axes.unicode_minus": False})
fig, axes = plt.subplots(2, 1, figsize=(10, 7.2), facecolor="white")
fig.subplots_adjust(left=.245, right=.96, top=.82, bottom=.11, hspace=.80)
fig.text(.055, .953, "SM2、SM3 与 SM4 单次调用耗时", weight="bold", size=20, color="#172B38")
handles = []
groups = [("64 B 消息", list(operations)[:4], 1, "ms"), ("4 KiB 消息", list(operations)[4:], 1000, "μs")]
for axis, (title, group, scale, unit) in zip(axes, groups):
    axis.set_title(title, loc="left", fontsize=13, weight="bold", pad=9, color="#213D4C")
    for i, name in enumerate(runtimes):
        label, color, marker = styles[name]
        y = [j + (i - (len(runtimes) - 1) / 2) * .18 for j in range(len(group))]
        points = [[v * scale for v in samples[name, op].values()] for op in group]
        center = [median(s) for s in points]
        quartiles = [quantiles(s, n=4, method="inclusive") for s in points]
        bars = [[m-q[0] for m,q in zip(center, quartiles)], [q[2]-m for m,q in zip(center, quartiles)]]
        handle = axis.errorbar(center, y, xerr=bars, fmt=marker, color=color, markersize=6.6,
                               capsize=3, elinewidth=1.6, label=label)
        if axis is axes[0]:
            handles.append(handle)
    axis.set_xscale("log")
    axis.xaxis.set_major_locator(ticker.LogLocator(base=10, subs=(1, 2, 5)))
    axis.xaxis.set_major_formatter(ticker.FuncFormatter(lambda x, _: f"{x:g}"))
    axis.xaxis.set_minor_formatter(ticker.NullFormatter())
    axis.set_axisbelow(True)
    axis.grid(axis="x", which="major", color="#DCE4E7")
    axis.set_yticks(range(len(group)), [operations[op] for op in group])
    axis.set_ylim(len(group)-.50, -.50)
    axis.set_xlabel(f"耗时（{unit}，对数刻度）", labelpad=4, color="#425761", size=10)
    axis.tick_params(axis="both", length=0, labelsize=11)
    axis.spines[["left", "right", "top"]].set_visible(False)
    axis.spines["bottom"].set_color("#CAD5DA")
fig.legend(handles=handles, loc="upper left", bbox_to_anchor=(.047,.915), frameon=False,
           ncol=len(runtimes), fontsize=11, columnspacing=1.5)
fig.text(.055, .028, "每项 7 轮。点为轮次均值的中位数，横线为第 25–75 百分位。越靠左，单次调用越快。", size=10, color="#415863")
fig.savefig(root / "latency.png", dpi=160)
print("| 操作 | 输入 | " + " | ".join(styles[n][0] for n in runtimes) + " |")
print("| --- | --- | " + " | ".join("---:" for _ in runtimes) + " |")
for _, group, scale, unit in groups:
    for op in group:
        vals = [f"{median(samples[name, op].values()) * scale:,.2f} {unit}" for name in runtimes]
        print(f"| {operations[op]} | {'64 B' if scale == 1 else '4 KiB'} | " + " | ".join(vals) + " |")
