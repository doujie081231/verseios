#!/usr/bin/env python3
"""Horizon 上游源码的 iOS 适配补丁。

CI 每次 checkout 上游 pinned tag（Rayan-XOO/horizon android-v0.4.7）后运行本脚本：
逐条做「精确文本替换」，替换前断言原样存在，避免上游漂移时静默改错。
每条都要写明原因，方便上游修好后逐条删除。

用法：python3 ios_patches.py <horizon 源码根目录>
"""

import pathlib
import sys

# (相对路径, 原文本, 新文本, 原因)
PATCHES = [
    (
        "crates/horizon-threads/src/allocator_stats.rs",
        "std::ffi::CStr::from_ptr(raw)",
        "std::ffi::CStr::from_ptr(raw.cast())",
        "Apple 平台 c_char 是 i8，而 mimalloc 的 mi_stats_get_json 返回 *mut u8",
    ),
    (
        "crates/horizon-client-input/Cargo.toml",
        "[target.'cfg(not(target_os = \"android\"))'.dependencies]",
        "[target.'cfg(not(any(target_os = \"android\", target_os = \"ios\")))'.dependencies]",
        "arboard 没有 iOS 后端，且它的 wayland-data-control feature 会把 wayland-backend 拉进 iOS 依赖图",
    ),
    (
        "crates/horizon-client-input/src/clipboard.rs",
        "#[cfg(target_os = \"android\")]\nmod arboard {",
        "#[cfg(any(target_os = \"android\", target_os = \"ios\"))]\nmod arboard {",
        "让 iOS 复用 Android 的内存剪贴板回退实现",
    ),
    (
        "crates/horizon-hdr/src/lib.rs",
        "#[cfg(not(target_os = \"macos\"))]\npub fn open_vulkan_device(",
        "#[cfg(not(any(target_os = \"macos\", target_os = \"ios\")))]\npub fn open_vulkan_device(",
        "iOS 走 Metal，wgpu-hal 没有编译 Vulkan 后端",
    ),
    (
        "crates/horizon-hdr/src/lib.rs",
        "    #[cfg(not(target_os = \"macos\"))]\n    {",
        "    #[cfg(not(any(target_os = \"macos\", target_os = \"ios\")))]\n    {",
        "set_metadata 的 Vulkan 分支同样不能进 iOS",
    ),
    (
        "crates/horizon-hdr/src/lib.rs",
        "    #[cfg(target_os = \"macos\")]\n    let _ = (device, surface, peak, black);",
        "    #[cfg(any(target_os = \"macos\", target_os = \"ios\"))]\n    let _ = (device, surface, peak, black);",
        "Metal 分支（macOS/iOS）不消费这些参数，显式忽略以免 unused 警告变错误",
    ),
    (
        "crates/horizon-hdr/src/lib.rs",
        "#[cfg(not(target_os = \"macos\"))]\nfn metadata(",
        "#[cfg(not(any(target_os = \"macos\", target_os = \"ios\")))]\nfn metadata(",
        "HDR 元数据只对 Vulkan 交换链有意义",
    ),
    (
        "crates/horizon-client-input/src/keybinds.rs",
        "    #[cfg(not(target_os = \"android\"))]\n    use winit::platform::modifier_supplement::KeyEventExtModifierSupplement;",
        "    #[cfg(not(any(target_os = \"android\", target_os = \"ios\")))]\n    use winit::platform::modifier_supplement::KeyEventExtModifierSupplement;",
        "winit 的 modifier_supplement 在 iOS 后端没有实现",
    ),
    (
        "crates/horizon-client-input/src/keybinds.rs",
        "    #[cfg(target_os = \"android\")]\n    let key = event.logical_key.clone();",
        "    #[cfg(any(target_os = \"android\", target_os = \"ios\"))]\n    let key = event.logical_key.clone();",
        "iOS 和 Android 一样退回逻辑键，不做布局去修饰键处理",
    ),
    (
        "crates/horizon-client-input/src/keybinds.rs",
        "    #[cfg(not(target_os = \"android\"))]\n    let key = event.key_without_modifiers();",
        "    #[cfg(not(any(target_os = \"android\", target_os = \"ios\")))]\n    let key = event.key_without_modifiers();",
        "同上：iOS 不调用 key_without_modifiers",
    ),
    (
        "crates/horizon-client-render/src/gfx/surface_setup.rs",
        "    #[cfg(not(target_os = \"macos\"))]\n    let opened = match info.backend {",
        "    #[cfg(not(any(target_os = \"macos\", target_os = \"ios\")))]\n    let opened = match info.backend {",
        "iOS 没有 Vulkan 后端，设备打开走 wgpu 默认（Metal）",
    ),
    (
        "crates/horizon-client-render/src/gfx/surface_setup.rs",
        "    #[cfg(target_os = \"macos\")]\n    let opened = None;",
        "    #[cfg(any(target_os = \"macos\", target_os = \"ios\"))]\n    let opened = None;",
        "同上：iOS 复用 macOS 的无 Vulkan 分支",
    ),
    (
        "crates/horizon-client/src/lib.rs",
        "#![cfg_attr(not(target_os = \"android\"), forbid(unsafe_code))]",
        "#![cfg_attr(not(any(target_os = \"android\", target_os = \"ios\")), forbid(unsafe_code))]",
        "iOS 与 Android 一样允许引擎内部 unsafe（原生 mod 加载等平台代码）",
    ),
]


def main() -> int:
    root = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else "horizon")
    failed = False
    for rel, old, new, why in PATCHES:
        path = root / rel
        if not path.is_file():
            print(f"::error title=ios patch::missing file {rel}")
            failed = True
            continue
        text = path.read_text()
        if new in text:
            print(f"skip (already patched): {rel}")
            continue
        if old not in text:
            print(f"::error title=ios patch::pattern not found in {rel}: {old}")
            failed = True
            continue
        path.write_text(text.replace(old, new, 1))
        print(f"patched {rel}: {why}")
    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
