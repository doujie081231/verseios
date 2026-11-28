# UI 一致性基线与差分体系

> 对应 Spec：`.trae/specs/port-launcher-ui-to-ios`
> 作用：为「Android 基准 → iOS 待测」提供可量化、可复跑、可拦截的视觉验收。

## 1. 对照设备矩阵

| 用途 | 逻辑尺寸 | 像素密度 | 说明 |
| --- | --- | --- | --- |
| 主基准（Android） | 375 × 667 dp | @2x（750 × 1334 px） | 对齐 iPhone SE 2 代，dp ↔ pt 1:1 |
| 主基准（iOS） | 375 × 667 pt | @2x（750 × 1334 px） | 与上一行像素级同尺寸 |
| 次基准（Android） | 393 × 852 dp | @3x（1179 × 2556 px） | 对齐 iPhone 15 逻辑尺寸 |
| 次基准（iOS） | 393 × 852 pt | @3x（1179 × 2556 px） | 与上一行像素级同尺寸 |

换算规则：**1dp = 1pt = 1 逻辑单位**，比对一律在同一像素尺寸下进行，不做缩放。
Android 侧通过 `adb shell wm size 750x1334 && adb shell wm density 320` 对齐基准分辨率，采集完成后再 `wm size reset && wm density reset`。

## 2. 阈值

| 指标 | 阈值 | 来源 |
| --- | --- | --- |
| 单像素通道容差 | 6 / 255 | 抗锯齿噪声 |
| 失配面积占比 | ≤ 0.2% | `max_mismatch_ratio` |
| 颜色 ΔE2000（失配像素 p99） | ≤ 2.0 | `delta_e_max` |
| 几何偏差 | ≤ 1 px（逻辑 1dp） | `max_geometry_px` |
| 结构相似度 SSIM | ≥ 0.995 | `min_ssim` |

## 3. 差异白名单

`parity_config.json` 的 `whitelist` 按页面名登记矩形区域，每条必须写 `reason`；`compare.py` 会把白名单区域从失配掩码中剔除，并在报告中列出被剔除的像素数。
允许登记的类型仅限：系统状态栏/安全区、滚动条淡出帧、字体抗锯齿边缘（≤1px）、视频背景任意帧、首次组合的入场动画帧。
**不允许**整页忽略；白名单区域面积总和不得超过画面 8%。

## 4. 采集（Android）

```powershell
# 单张
python ui-parity/capture.py --serial <device> --name home --out baselines/android

# 按步骤表批量（步骤表格式见 capture.py 头部说明）
python ui-parity/capture.py --serial <device> --steps ui-parity/pages.example.json --out baselines/android
```

## 5. 差分

```powershell
python ui-parity/compare.py --baseline baselines/android/home.png --candidate baselines/ios/home.png --page home --out reports/home
```

产物：`report.json`（几何偏差、失配占比、ΔE、SSIM、白名单剔除量、通过/失败）、`diff.png`（失配红色叠加图）。

## 6. 每页六状态

`light` / `dark` / `loading` / `empty` / `error` / `long`，命名规则 `<page>.<state>.png`；缺状态的页面按未通过处理。
