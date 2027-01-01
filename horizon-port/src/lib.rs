//! Horizon on iOS：静态库入口，由启动器 ObjC 桥在主线程调用。
//!
//! 结构与 `horizon-android`（cdylib + `android_main`）对称：
//! - [`horizon_ios_prepare`]：首次准备（Mojang 文件 + 派生包），后台线程跑，进度用 [`horizon_ios_status`] 读；
//! - [`horizon_ios_start`]：进入游戏循环，阻塞到玩家退出；
//! - [`horizon_ios_version`] / [`horizon_ios_ready`]：卡片展示与状态判断用的轻量查询。
//!
//! iOS 侧约束：winit 要求事件循环在主线程创建并运行，所以 `horizon_ios_start`
//! 必须在主线程调用，并且此后不再回到自己的 runloop（界面由 Horizon 自己绘制）。

use std::ffi::{CStr, CString};
use std::os::raw::c_char;
use std::sync::Mutex;

/// 与 Android 的 `android_setup` 同一份实现（JNI 导出在 iOS 上被 cfg 掉），
/// 这里按路径收进来，让「Mojang 文件 + 派生包」的准备逻辑两端共用。
#[path = "../../horizon-client/src/android_setup.rs"]
mod setup;

/// 把 C 字符串读成 String；空指针返回 None。
///
/// # Safety
/// `p` 必须是有效的 NUL 结尾 C 字符串，或在调用期间保持有效。
unsafe fn read_cstr(p: *const c_char) -> Option<String> {
    if p.is_null() {
        return None;
    }
    let raw = unsafe { CStr::from_ptr(p) };
    Some(String::from_utf8_lossy(raw.to_bytes()).into_owned())
}

/// 首次准备：下载并解包 26.3 的客户端/资源与派生包（约 700MB），后台线程执行。
///
/// `derived_url` 为空时只认 `home/horizon-derived.zip`（与 Android 的 nativeStart 一致）。
/// 重复调用无副作用；进度与结果通过 [`horizon_ios_status`] 读取。
///
/// # Safety
/// 两个指针都必须是有效的 NUL 结尾 C 字符串。
#[unsafe(no_mangle)]
pub unsafe extern "C" fn horizon_ios_prepare(home: *const c_char, derived_url: *const c_char) -> i32 {
    let Some(home) = (unsafe { read_cstr(home) }) else {
        return 2;
    };
    if home.trim().is_empty() {
        return 3;
    }
    let url = unsafe { read_cstr(derived_url) }.unwrap_or_default();
    let dir = std::path::PathBuf::from(home.trim());
    if std::fs::create_dir_all(&dir).is_err() {
        return 4;
    }
    // 准备流程读这些环境变量决定 resources 落点（与 android_main 一致）
    // SAFETY: 仍在调用线程、游戏线程未启动，没有并发读取。
    unsafe {
        std::env::set_var("HORIZON_HOME", &dir);
        if std::env::var_os("HORIZON_RESOURCES").is_none() {
            std::env::set_var("HORIZON_RESOURCES", dir.join("resources"));
        }
    }
    setup::start(dir, url);
    0
}

/// 准备状态行：`stage\tfilesDone\tfilesTotal\tbytesDone\tbytesTotal\tstate\terror`，
/// state = run / done / error / idle。指针在下一次调用前有效。
#[unsafe(no_mangle)]
pub extern "C" fn horizon_ios_status() -> *const c_char {
    static LAST: Mutex<Option<CString>> = Mutex::new(None);
    let text = setup::status_line().replace('\0', " ");
    let Ok(c) = CString::new(text) else {
        return std::ptr::null();
    };
    let mut slot = LAST.lock().unwrap_or_else(|e| e.into_inner());
    *slot = Some(c);
    slot.as_ref().map_or(std::ptr::null(), |s| s.as_ptr())
}

/// 派生数据是否已就绪（resources 下有 horizon-resources.json / facts.json）。
///
/// # Safety
/// `home` 必须是有效的 NUL 结尾 C 字符串。
#[unsafe(no_mangle)]
pub unsafe extern "C" fn horizon_ios_ready(home: *const c_char) -> i32 {
    match unsafe { read_cstr(home) } {
        Some(home) if !home.trim().is_empty() => {
            let dir = std::path::PathBuf::from(home.trim());
            i32::from(setup::ready(&dir.join("resources")))
        }
        _ => 0,
    }
}

/// 进入游戏主循环。阻塞直到玩家退出游戏。
///
/// 返回 0 表示正常退出，非 0 表示参数/环境问题（游戏自身的错误由崩溃报告与日志承担）。
///
/// # Safety
/// `home` 必须是有效的 NUL 结尾 C 字符串；调用必须发生在主线程、且在任何游戏线程启动之前。
#[unsafe(no_mangle)]
pub unsafe extern "C" fn horizon_ios_start(home: *const c_char) -> i32 {
    let Some(home) = (unsafe { read_cstr(home) }) else {
        return 2;
    };
    if home.trim().is_empty() {
        return 3;
    }
    let dir = std::path::PathBuf::from(home.trim());
    if std::fs::create_dir_all(&dir).is_err() {
        return 4;
    }

    // SAFETY: 仍在主线程、游戏线程尚未启动，没有并发读取这些变量的代码。
    unsafe {
        std::env::set_var("HORIZON_HOME", &dir);
        if std::env::var_os("HORIZON_RESOURCES").is_none() {
            std::env::set_var("HORIZON_RESOURCES", dir.join("resources"));
        }
        std::env::set_var("HOME", &dir);
        std::env::set_var("HORIZON_CACHE", dir.join("horizon-cache"));
        std::env::set_var("TMPDIR", dir.join("tmp"));
    }
    for sub in ["saves", "resourcepacks", "mods", "shaderpacks"] {
        let _ = std::fs::create_dir_all(dir.join(sub));
    }
    let _ = std::env::set_current_dir(&dir);

    // entry::main 走到游戏循环，直到玩家退出才返回（与桌面可执行文件同一入口）。
    eprintln!("[Horizon] horizon_ios_start -> entry::main");
    horizon_client::entry::main();
    eprintln!("[Horizon] entry::main 意外返回");
    0
}

/// 引擎版本：供启动器在「Rust 版」卡片上展示，不启动游戏。
#[unsafe(no_mangle)]
pub extern "C" fn horizon_ios_version() -> *const c_char {
    static VERSION: &[u8] = b"0.4.7\0";
    VERSION.as_ptr().cast()
}
