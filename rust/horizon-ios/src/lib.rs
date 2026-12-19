//! Horizon on iOS：静态库入口，由启动器 ObjC 桥在主线程调用。
//!
//! 结构与 `horizon-android`（cdylib + `android_main`）对称：只做「准备目录与环境变量」，
//! 真正的启动交给 `horizon_client::entry::main`，游戏循环由 winit 的 UIKit 后端驱动。
//!
//! iOS 侧约束：winit 要求事件循环在主线程创建并运行，所以调用方必须在主线程调用
//! [`horizon_ios_start`]，并且此后不再回到自己的 runloop（界面由 Horizon 自己绘制）。

use std::ffi::CStr;
use std::os::raw::c_char;

/// 进入游戏主循环。阻塞直到玩家退出游戏。
///
/// `home`：游戏主目录（launcher 的 `files/horizon`），里面的 `resources/` 放派生包数据。
/// 返回 0 表示正常退出，非 0 表示参数/环境问题（游戏自身的错误由崩溃报告与日志承担）。
///
/// # Safety
/// `home` 必须是有效的 NUL 结尾 C 字符串；调用必须发生在主线程、且在任何游戏线程启动之前。
#[unsafe(no_mangle)]
pub unsafe extern "C" fn horizon_ios_start(home: *const c_char) -> i32 {
    if home.is_null() {
        return 2;
    }
    let raw = unsafe { CStr::from_ptr(home) };
    let home = String::from_utf8_lossy(raw.to_bytes()).into_owned();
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
    horizon_client::entry::main();
    0
}

/// 引擎版本：供启动器在「Rust 版」卡片上展示，不启动游戏。
#[unsafe(no_mangle)]
pub extern "C" fn horizon_ios_version() -> *const c_char {
    // 静态字符串，长度与内容固定，无需释放。
    static VERSION: &[u8] = b"0.4.7\0";
    VERSION.as_ptr().cast()
}
