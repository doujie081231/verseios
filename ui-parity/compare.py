#!/usr/bin/env python3
"""UI 一致性差分：几何偏差 + CIEDE2000 + SSIM + 差异图。

用法：
    python compare.py --baseline a.png --candidate b.png --page home --out reports/home [--config parity_config.json]

输出（--out 目录）：
    report.json  量化指标与通过/失败判定
    diff.png     差异叠加图（失配像素标红）

退出码：0 通过，1 失败，2 输入错误。
"""
import argparse
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image


def load_rgb(path: Path) -> np.ndarray:
    with Image.open(path) as im:
        return np.asarray(im.convert("RGB"), dtype=np.float32)


def srgb_to_lab(rgb: np.ndarray) -> np.ndarray:
    """rgb: (N, 3) 0..255 -> lab (N, 3)"""
    c = rgb / 255.0
    c = np.where(c <= 0.04045, c / 12.92, ((c + 0.055) / 1.055) ** 2.4)
    m = np.array([[0.4124564, 0.3575761, 0.1804375],
                  [0.2126729, 0.7151522, 0.0721750],
                  [0.0193339, 0.1191920, 0.9503041]])
    xyz = c @ m.T
    xyz = xyz / np.array([0.95047, 1.0, 1.08883])
    eps = 216 / 24389
    kappa = 24389 / 27

    def f(t):
        return np.where(t > eps, np.cbrt(t), (kappa * t + 16) / 116)

    fx, fy, fz = f(xyz[:, 0]), f(xyz[:, 1]), f(xyz[:, 2])
    return np.stack([116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz)], axis=1)


def ciede2000(lab1: np.ndarray, lab2: np.ndarray) -> np.ndarray:
    """逐像素 CIEDE2000"""
    L1, a1, b1 = lab1[:, 0], lab1[:, 1], lab1[:, 2]
    L2, a2, b2 = lab2[:, 0], lab2[:, 1], lab2[:, 2]
    C1 = np.hypot(a1, b1)
    C2 = np.hypot(a2, b2)
    Cbar = (C1 + C2) / 2
    G = 0.5 * (1 - np.sqrt(Cbar ** 7 / (Cbar ** 7 + 25.0 ** 7)))
    a1p, a2p = (1 + G) * a1, (1 + G) * a2
    C1p, C2p = np.hypot(a1p, b1), np.hypot(a2p, b2)
    h1p = np.degrees(np.arctan2(b1, a1p)) % 360
    h2p = np.degrees(np.arctan2(b2, a2p)) % 360
    dh = h2p - h1p
    dh = np.where(dh > 180, dh - 360, np.where(dh < -180, dh + 360, dh))
    dLp = L2 - L1
    dCp = C2p - C1p
    dHp = 2 * np.sqrt(C2p * C1p) * np.sin(np.radians(dh / 2))
    Lbar = (L1 + L2) / 2
    Cbarp = (C1p + C2p) / 2
    hsum = h1p + h2p
    hbarp = np.where(np.abs(h1p - h2p) > 180, np.where(hsum < 360, (hsum + 360) / 2, (hsum - 360) / 2), hsum / 2)
    T = (1 - 0.17 * np.cos(np.radians(hbarp - 30))
         + 0.24 * np.cos(np.radians(2 * hbarp))
         + 0.32 * np.cos(np.radians(3 * hbarp + 6))
         - 0.20 * np.cos(np.radians(4 * hbarp - 63)))
    dtheta = 30 * np.exp(-(((hbarp - 275) / 25) ** 2))
    Rc = 2 * np.sqrt(Cbarp ** 7 / (Cbarp ** 7 + 25.0 ** 7))
    Sl = 1 + (0.015 * (Lbar - 50) ** 2) / np.sqrt(20 + (Lbar - 50) ** 2)
    Sc = 1 + 0.045 * Cbarp
    Sh = 1 + 0.015 * Cbarp * T
    Rt = -np.sin(np.radians(2 * dtheta)) * Rc
    return np.sqrt((dLp / Sl) ** 2 + (dCp / Sc) ** 2 + (dHp / Sh) ** 2
                   + Rt * (dCp / Sc) * (dHp / Sh))


def ssim_gray(a: np.ndarray, b: np.ndarray, block: int = 8) -> float:
    ga = a.mean(axis=2)
    gb = b.mean(axis=2)
    h, w = ga.shape
    bh, bw = h // block, w // block
    if bh == 0 or bw == 0:
        return 1.0
    ga = ga[:bh * block, :bw * block].reshape(bh, block, bw, block).mean(axis=(1, 3))
    gb = gb[:bh * block, :bw * block].reshape(bh, block, bw, block).mean(axis=(1, 3))
    c1, c2 = (0.01 * 255) ** 2, (0.03 * 255) ** 2
    mu_a, mu_b = ga.mean(), gb.mean()
    var_a, var_b = ga.var(), gb.var()
    cov = ((ga - mu_a) * (gb - mu_b)).mean()
    return float(((2 * mu_a * mu_b + c1) * (2 * cov + c2))
                 / ((mu_a ** 2 + mu_b ** 2 + c1) * (var_a + var_b + c2)))


def rect_mask(shape, rects):
    mask = np.zeros(shape[:2], dtype=bool)
    h, w = shape[:2]
    for r in rects:
        x0 = max(0, min(w, int(r.get("x", 0))))
        y0 = max(0, min(h, int(r.get("y", 0))))
        x1 = max(0, min(w, x0 + int(r.get("w", 0))))
        y1 = max(0, min(h, y0 + int(r.get("h", 0))))
        if x1 > x0 and y1 > y0:
            mask[y0:y1, x0:x1] = True
    return mask


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--baseline", required=True)
    ap.add_argument("--candidate", required=True)
    ap.add_argument("--page", default="default")
    ap.add_argument("--config", default=str(Path(__file__).with_name("parity_config.json")))
    ap.add_argument("--out", required=True)
    args = ap.parse_args()

    base_path, cand_path = Path(args.baseline), Path(args.candidate)
    if not base_path.exists() or not cand_path.exists():
        print(f"输入文件不存在: {base_path} / {cand_path}", file=sys.stderr)
        return 2

    cfg = json.loads(Path(args.config).read_text(encoding="utf-8"))
    th = cfg["thresholds"]
    whitelist = list(cfg.get("whitelist", {}).get("default", []))
    whitelist += list(cfg.get("whitelist", {}).get(args.page, []))

    a = load_rgb(base_path)
    b = load_rgb(cand_path)
    if a.shape != b.shape:
        report = {"page": args.page, "passed": False,
                  "reason": f"尺寸不一致 baseline={a.shape[1]}x{a.shape[0]} candidate={b.shape[1]}x{b.shape[0]}"}
    else:
        h, w = a.shape[:2]
        diff = np.abs(a - b).max(axis=2)
        raw_mask = diff > th["pixelChannelTolerance"]
        wl = rect_mask(a.shape, whitelist)
        mask = raw_mask & ~wl
        whitelisted_px = int((raw_mask & wl).sum())
        mismatch_ratio = float(mask.mean())

        ys, xs = np.nonzero(mask)
        if xs.size:
            bbox = {"x": int(xs.min()), "y": int(ys.min()),
                    "w": int(xs.max() - xs.min() + 1), "h": int(ys.max() - ys.min() + 1)}
        else:
            bbox = None

        if xs.size:
            idx = np.arange(xs.size)
            if xs.size > 50000:
                idx = np.linspace(0, xs.size - 1, 50000).astype(int)
            lab_a = srgb_to_lab(a[ys[idx], xs[idx]])
            lab_b = srgb_to_lab(b[ys[idx], xs[idx]])
            de = ciede2000(lab_a, lab_b)
            de_p99 = float(np.percentile(de, 99))
            de_max = float(de.max())
        else:
            de_p99 = de_max = 0.0

        ssim = ssim_gray(a, b)

        passed = (
            mismatch_ratio <= th["maxMismatchRatio"]
            and de_p99 <= th["deltaEMax"]
            and ssim >= th["minSsim"]
            and (bbox is None or max(bbox["w"], bbox["h"]) <= th["maxGeometryPx"] or mismatch_ratio <= th["maxMismatchRatio"])
        )
        report = {
            "page": args.page,
            "passed": bool(passed),
            "size": {"w": w, "h": h},
            "mismatchPixels": int(mask.sum()),
            "mismatchRatio": mismatch_ratio,
            "whitelistedPixels": whitelisted_px,
            "whitelistEntries": [r.get("name", "?") for r in whitelist],
            "deltaEP99": de_p99,
            "deltaEMax": de_max,
            "ssim": ssim,
            "geometryBBox": bbox,
            "thresholds": th,
        }

        out_dir = Path(args.out)
        out_dir.mkdir(parents=True, exist_ok=True)
        overlay = (b * 0.35).astype(np.uint8)
        overlay[mask] = [255, 0, 0]
        Image.fromarray(overlay).save(out_dir / "diff.png")

    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)
    (out_dir / "report.json").write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False, indent=2))
    return 0 if report.get("passed") else 1


if __name__ == "__main__":
    sys.exit(main())
