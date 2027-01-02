#!/usr/bin/env python3
"""Horizon 上游源码的 iOS 适配补丁。

CI 每次 checkout 上游 pinned tag（Rayan-XOO/horizon android-v0.4.7）后运行本脚本：
逐条做「精确文本替换」，替换前断言原样存在，避免上游漂移时静默改错。
每条都写明原因，方便上游修好后逐条删除。

用法：python3 ios_patches.py <horizon 源码根目录>
"""

import pathlib
import sys

SETUP = "crates/horizon-client/src/android_setup.rs"

WIT_EL = "third_party/winit/src/platform_impl/ios/event_loop.rs"
WIT_WIN = "third_party/winit/src/platform_impl/ios/window.rs"
WIT_AS = "third_party/winit/src/platform_impl/ios/app_state.rs"
HZ_LOADING_WIN = "crates/horizon-client/src/game/loading_window.rs"
HZ_GFX = "crates/horizon-client-render/src/gfx.rs"

# 首次准备流程要补的两个平台无关入口（iOS 走 C FFI，Android 走 JNI）
IOS_SETUP_ENTRY = '''/// iOS 入口：在后台线程跑首次准备（与 nativeStart 等价），重复调用无副作用。
pub fn start(home: PathBuf, url: String) {
    {
        let mut s = STATUS.lock().unwrap_or_else(|e| e.into_inner());
        if s.as_ref().is_some_and(|s| s.running) {
            return;
        }
        *s = Some(Status { running: true, ..Status::default() });
    }
    std::thread::spawn(move || {
        let result = std::panic::catch_unwind(|| run(&home, &url))
            .unwrap_or_else(|_| Err("internal error".into()));
        if let Err(e) = &result {
            log::error!("setup: {e}");
        }
        set(|s| {
            s.running = false;
            s.done = result.is_ok();
            s.error = result.err().unwrap_or_default();
        });
    });
}

/// iOS 入口：状态行（stage\\tfilesDone\\tfilesTotal\\tbytesDone\\tbytesTotal\\tstate\\terror）。
pub fn status_line() -> String {
    let s = STATUS.lock().unwrap_or_else(|e| e.into_inner()).clone().unwrap_or_default();
    let state = if s.running {
        "run"
    } else if s.done {
        "done"
    } else if !s.error.is_empty() {
        "error"
    } else {
        "idle"
    };
    format!(
        "{}\\t{}\\t{}\\t{}\\t{}\\t{}\\t{}",
        s.stage,
        FILES_DONE.load(Ordering::Relaxed),
        FILES_TOTAL.load(Ordering::Relaxed),
        BYTES_DONE.load(Ordering::Relaxed),
        BYTES_TOTAL.load(Ordering::Relaxed),
        state,
        s.error.replace('\\t', " ")
    )
}

fn jstring(env: &mut jni::JNIEnv'''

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
    (SETUP, "fn run(home: &Path, derived: &str) -> Result<(), String> {", "pub fn run(home: &Path, derived: &str) -> Result<(), String> {",
     "iOS 复用同一份准备实现，需要公开 run"),
    (SETUP, "fn jstring(env: &mut jni::JNIEnv", IOS_SETUP_ENTRY,
     "给 iOS 补上准备入口与状态读取（Android 走 JNI，这里走 C FFI）"),
    (SETUP, "fn jstring(env: &mut jni::JNIEnv",
     "#[cfg(target_os = \"android\")]\nfn jstring(env: &mut jni::JNIEnv",
     "jni 只在 Android 目标存在"),
    (SETUP,
     "#[unsafe(no_mangle)]\nextern \"system\" fn Java_dev_horizonlab_horizon_SetupActivity_nativeReady(",
     "#[cfg(target_os = \"android\")]\n#[unsafe(no_mangle)]\nextern \"system\" fn Java_dev_horizonlab_horizon_SetupActivity_nativeReady(",
     "JNI 导出仅 Android 编译"),
    (SETUP,
     "#[unsafe(no_mangle)]\nextern \"system\" fn Java_dev_horizonlab_horizon_SetupActivity_nativeDefaultUrl",
     "#[cfg(target_os = \"android\")]\n#[unsafe(no_mangle)]\nextern \"system\" fn Java_dev_horizonlab_horizon_SetupActivity_nativeDefaultUrl",
     "JNI 导出仅 Android 编译"),
    (SETUP,
     "#[unsafe(no_mangle)]\nextern \"system\" fn Java_dev_horizonlab_horizon_SetupActivity_nativeStart(",
     "#[cfg(target_os = \"android\")]\n#[unsafe(no_mangle)]\nextern \"system\" fn Java_dev_horizonlab_horizon_SetupActivity_nativeStart(",
     "JNI 导出仅 Android 编译"),
    (SETUP,
     "#[unsafe(no_mangle)]\nextern \"system\" fn Java_dev_horizonlab_horizon_SetupActivity_nativeStatus",
     "#[cfg(target_os = \"android\")]\n#[unsafe(no_mangle)]\nextern \"system\" fn Java_dev_horizonlab_horizon_SetupActivity_nativeStatus",
     "JNI 导出仅 Android 编译"),
    # ---- winit iOS 后端：允许被宿主 App 嵌入 ----
    # winit 假设自己就是 App 入口（先断言没有任何 UIApplication，再自己调 UIApplicationMain）。
    # 我们的启动器是 Compose 壳，UIApplicationMain 早就跑过了，原样调用会 panic。
    (WIT_EL,
     r'''        let application: Option<Retained<UIApplication>> =
            unsafe { msg_send_id![UIApplication::class(), sharedApplication] };
        assert!(
            application.is_none(),
            "\
                `EventLoop` cannot be `run` after a call to `UIApplicationMain` on iOS\nNote: \
             `EventLoop::run_app` calls `UIApplicationMain` on iOS",
        );''',
     r'''        let application: Option<Retained<UIApplication>> =
            unsafe { msg_send_id![UIApplication::class(), sharedApplication] };
        // 嵌入式宿主（Compose 启动器）：本进程已调用过 UIApplicationMain，winit 不能再当 App 入口，
        // 否则会 panic。这里改成「跳过 UIApplicationMain，由宿主驱动主 run loop」。
        let embedded = application.is_some();
        eprintln!("[Winit] run_app 进入 embedded={embedded}");''',
     "宿主 App 已启动时不再 panic，转为嵌入式运行"),
    (WIT_EL,
     r'''        unsafe {
            UIApplicationMain(
                *_NSGetArgc(),
                NonNull::new(*_NSGetArgv()).unwrap(),
                // We intentionally override neither the application nor the delegate, to allow the
                // user to do so themselves!
                None,
                None,
            )
        };
        unreachable!()''',
     r'''        if embedded {
            // 宿主已启动：不调 UIApplicationMain，直接驱动已有主 run loop。
            // 生命周期通知由宿主（VerseHorizonBridge）异步补发，避免渲染器初始化
            // 嵌在通知回调里把主线程栈压爆（KERN_PROTECTION_FAILURE）。
            extern "C" {
                fn CFRunLoopRun();
            }
            eprintln!("[Winit] 观察者已注册，进入 CFRunLoopRun");
            unsafe { CFRunLoopRun() };
            unreachable!()
        }
        unsafe {
            UIApplicationMain(
                *_NSGetArgc(),
                NonNull::new(*_NSGetArgv()).unwrap(),
                // We intentionally override neither the application nor the delegate, to allow the
                // user to do so themselves!
                None,
                None,
            )
        };
        unreachable!()''',
     "嵌入式分支：只驱动 CFRunLoop，生命周期事件交给宿主异步补发"),
    # 场景化 App（iOS 13+，新版 SDK 强制 UIScene）里，initWithFrame 出来的 UIWindow
    # 没有 windowScene，layer 不受场景管理，Metal 表面创建时会 SIGSEGV。
    # 这里在窗口创建后把它挂到当前活跃的 UIWindowScene 上。
    (WIT_WIN,
     r'''pub struct Inner {''',
     r'''// ---- Verse: 把游戏视图嵌进宿主启动器窗口 ----
// 实测（latestlog / 崩溃报告）：winit 的 UIWindow 刚建好挂上场景时 UIApplication.windows
// 是 2，1 秒后回到 1 —— 游戏窗口既不在 app.windows 也不在任何 scene.windows 里。
// 也就是说嵌入式宿主下靠 UIWindow 自己上屏这条路走不通；之前「记住地址再拉回来」
// 还因为窗口对象已失效，在 objc_msgSend 里指针认证崩溃（EXC_BAD_ACCESS / PAC failure）。
//
// 改成：把 winit 的视图直接塞进宿主窗口的视图树。宿主窗口本来就在屏幕上，
// 视图进去就一定能画出来，不再依赖 winit 窗口自己的场景归属。
static VERSE_GAME_WINDOW: std::sync::atomic::AtomicUsize = std::sync::atomic::AtomicUsize::new(0);

fn verse_class_name(obj: *mut AnyObject) -> String {
    extern "C" {
        fn NSStringFromClass(cls: *mut AnyObject) -> *mut AnyObject;
    }
    unsafe {
        if obj.is_null() {
            return "nil".to_string();
        }
        let cls: *mut AnyObject = msg_send![obj, class];
        let name = NSStringFromClass(cls);
        if name.is_null() {
            return "?".to_string();
        }
        let utf8: *const std::os::raw::c_char = msg_send![name, UTF8String];
        if utf8.is_null() {
            return "?".to_string();
        }
        std::ffi::CStr::from_ptr(utf8).to_string_lossy().into_owned()
    }
}

/// 宿主每秒调用：窗口已经不在场景里时，把游戏视图嵌进宿主窗口。
/// 返回 0=还没有游戏窗口，1=窗口本来就在场景里（不动），2=刚嵌入，3=没找到宿主窗口。
#[unsafe(no_mangle)]
pub extern "C" fn verse_ios_attach_game_view() -> i32 {
    let addr = VERSE_GAME_WINDOW.load(std::sync::atomic::Ordering::Relaxed);
    if addr == 0 {
        return 0;
    }
    // SAFETY: 创建时 clone 出的 +1 引用被永久泄漏（一个进程最多几个窗口），
    // 所以这个地址在进程结束前一直有效。
    unsafe {
        let game: *mut AnyObject = addr as *mut AnyObject;
        let app: *mut AnyObject = msg_send![UIApplication::class(), sharedApplication];
        if app.is_null() {
            return 0;
        }
        let windows: *mut AnyObject = msg_send![app, windows];
        let count: usize = msg_send![windows, count];
        let mut host: *mut AnyObject = std::ptr::null_mut();
        for i in 0..count {
            let w: *mut AnyObject = msg_send![windows, objectAtIndex: i];
            if w == game {
                return 1;
            }
            if host.is_null() && !verse_class_name(w).contains("Winit") {
                host = w;
            }
        }
        if host.is_null() {
            return 3;
        }
        let host_vc: *mut AnyObject = msg_send![host, rootViewController];
        let game_vc: *mut AnyObject = msg_send![game, rootViewController];
        if host_vc.is_null() || game_vc.is_null() {
            return 0;
        }
        let host_view: *mut AnyObject = msg_send![host_vc, view];
        let game_view: *mut AnyObject = msg_send![game_vc, view];
        if host_view.is_null() || game_view.is_null() {
            return 0;
        }
        let bounds: CGRect = msg_send![host_view, bounds];
        let _: () = msg_send![game_view, setFrame: bounds];
        let _: () = msg_send![game_view, setAutoresizingMask: 18usize];
        let _: () = msg_send![host_view, addSubview: game_view];
        eprintln!(
            "[Winit] 已把游戏视图嵌入宿主窗口 {}x{}",
            bounds.size.width, bounds.size.height
        );
        2
    }
}

pub struct Inner {''',
     "导出 verse_ios_attach_game_view：把 winit 视图嵌进宿主窗口（UIWindow 上屏在本宿主里不生效）"),
    (WIT_WIN,
     r'''        let this: Retained<Self> = unsafe { msg_send_id![mtm.alloc(), initWithFrame: frame] };''',
     r'''        let this: Retained<Self> = unsafe { msg_send_id![mtm.alloc(), initWithFrame: frame] };

        // 记下这个窗口：多克隆一份引用并永久泄漏，宿主拿到的地址在进程结束前都有效
        // （winit 自己随时可能释放窗口，之前就是因为这个导致 objc_msgSend 指针认证崩溃）。
        std::mem::forget(this.clone());
        VERSE_GAME_WINDOW.store(
            &*this as *const Self as usize,
            std::sync::atomic::Ordering::Relaxed,
        );

        // 宿主是场景化 App：把窗口挂到活跃的 UIWindowScene 上（Metal 表面需要场景管理）。
        // 启动器的 Info.plist 只声明一个 UIWindowScene，所以取第一个即可；
        // 这里不引用 UIWindowScene 类型（objc2-ui-kit 未导出），直接用 AnyObject 传指针。
        unsafe {
            let app: *mut AnyObject = msg_send![UIApplication::class(), sharedApplication];
            if !app.is_null() {
                let scenes: *mut AnyObject = msg_send![app, connectedScenes];
                let all: *mut AnyObject = msg_send![scenes, allObjects];
                let scene_count: usize = msg_send![all, count];
                if scene_count > 0 {
                    let scene: *mut AnyObject = msg_send![all, objectAtIndex: 0usize];
                    let _: () = msg_send![&*this, setWindowScene: scene];
                }
                let _: () = msg_send![&*this, setHidden: false];
                let _: () = msg_send![&*this, makeKeyAndVisible];
                // 宿主是竖屏手机：游戏请求的是 1280x720，窗口比屏幕大好几倍，画面会被撑爆。
                // 这里把窗口拉到屏幕边界（等价于上游 screen dance 里「修正尺寸」那部分）。
                let screen = UIScreen::mainScreen(mtm);
                let bounds = screen.bounds();
                let _: () = msg_send![&*this, setFrame: bounds];
                // 启动器窗口是 level 0：把游戏窗口提到 1，保证它压在启动器之上，
                // 否则即使它是 key window，也可能被启动器的窗口盖住（现象是「还是启动器页面」）。
                let _: () = msg_send![&*this, setWindowLevel: 1.0f64];
                eprintln!(
                    "[Winit] 窗口尺寸改为屏幕 {}x{}，windowLevel=1",
                    bounds.size.width, bounds.size.height
                );
                let windows: *mut AnyObject = msg_send![app, windows];
                let count: usize = msg_send![windows, count];
                let mut classes = String::new();
                for i in 0..count {
                    let w: *mut AnyObject = msg_send![windows, objectAtIndex: i];
                    classes.push(' ');
                    classes.push_str(&verse_class_name(w));
                }
                eprintln!("[Winit] UIWindow 创建并挂到场景完成，上屏后 windows={count}:{classes}");
            }
        }''',
     "建窗口后记录指针（+1 泄漏引用），并打印窗口类名看它到底有没有进场景"),
    # ---- 关键：Poll 的「忙等定时器」会让主 run loop 永远进不了 wait ----
    # winit 用 0.1µs 的重复定时器模拟 Poll。只要有一个「已到期」的定时器存在，
    # CFRunLoop 就不会进入 sleeping 状态，于是：
    #   - CoreAnimation 的提交观察者（注册在 kCFRunLoopBeforeWaiting）永不执行 -> 画面冻结
    #   - winit 自己的 AfterWaiting/BeforeWaiting 观察者也不执行 -> 事件循环停摆，游戏窗口永不上屏
    # 现象就是：点了「Rust 版」后点击动效卡住、启动器冻结、引擎日志跑到 rest-ready 后没动静。
    # 改成 120Hz 节拍，让 run loop 每 8.3ms 真正睡一次，提交和事件都能跑起来。
    (WIT_AS,
     r'''            // Create a timer with a 0.1µs interval (1ns does not work) to mimic polling.
            // It is initially setup with a first fire time really far into the
            // future, but that gets changed to fire immediately in did_finish_launching
            let timer = CFRunLoopTimerCreate(
                ptr::null_mut(),
                f64::MAX,
                0.000_000_1,''',
     r'''            // 嵌入式宿主：不能再用 0.1µs 的「忙等」定时器 —— 有已到期的定时器时主 run loop
            // 不会进入 wait，CoreAnimation 提交（BeforeWaiting）和 winit 的事件观察者都跑不到，
            // 结果就是画面冻结、游戏窗口不上屏。这里改成 120Hz 节拍（Poll 变成每 8.3ms 唤醒）。
            // It is initially setup with a first fire time really far into the
            // future, but that gets changed to fire immediately in did_finish_launching
            let timer = CFRunLoopTimerCreate(
                ptr::null_mut(),
                f64::MAX,
                1.0 / 120.0,''',
     "Poll 改成 120Hz 节拍，让主 run loop 能进入 wait（否则 CA 不提交、窗口不上屏）"),
    (WIT_AS,
     r'''    fn start(&mut self) {
        unsafe { CFRunLoopTimerSetNextFireDate(self.timer, f64::MIN) }
    }''',
     r'''    fn start(&mut self) {
        // 「立刻触发」必须设为当前绝对时间。设成 f64::MIN 时，重复定时器的下一次触发时间
        // 仍然停留在远古的过去，run loop 会连续立即触发，效果与 0.1µs 忙等完全一样。
        unsafe { CFRunLoopTimerSetNextFireDate(self.timer, CFAbsoluteTimeGetCurrent()) }
    }''',
     "start() 用当前时间而不是 f64::MIN，否则重复定时器依旧立刻连续触发"),
    # ---- 诊断标记：主线程到底走到哪一步 ----
    # 之前的现象是「引擎日志跑到 rest-ready 后彻底安静」，无法判断卡在进入 run loop 之前
    # 还是之后。这几条 eprintln 会写进启动器的 latestlog.txt，用来看清事件循环是否真的在迭代。
    (WIT_AS,
     r'''pub fn did_finish_launching(mtm: MainThreadMarker) {
    let mut this = AppState::get_mut(mtm);''',
     r'''pub fn did_finish_launching(mtm: MainThreadMarker) {
    eprintln!("[Winit] did_finish_launching 收到");
    verse_stack_report("did_finish_launching");
    let mut this = AppState::get_mut(mtm);''',
     "诊断：确认宿主补发的 didFinishLaunching 通知被 winit 收到"),
    # ---- 主线程栈：iOS 只有 1MB，宿主 App 里嵌套很深 ----
    # 崩溃报告：SIGSEGV KERN_PROTECTION_FAILURE（栈保护页），最内层帧是
    # horizon_client_render::gfx::Renderer::new 的协程状态 —— pollster::block_on 把整个
    # future（含大缓冲区）放在栈上。这里把 future 装箱到堆，栈上只留指针。
    # 同时打印栈用量，方便判断还剩多少余量。
    (WIT_AS,
     r'''pub(crate) fn handle_nonuser_event(mtm: MainThreadMarker, event: EventWrapper) {
    handle_nonuser_events(mtm, std::iter::once(event))
}''',
     r'''fn verse_stack_report(tag: &str) {
    extern "C" {
        fn pthread_self() -> *mut core::ffi::c_void;
        fn pthread_get_stackaddr_np(thread: *mut core::ffi::c_void) -> *mut core::ffi::c_void;
        fn pthread_get_stacksize_np(thread: *mut core::ffi::c_void) -> usize;
    }
    let here = &tag as *const &str as usize;
    // SAFETY: 只读当前线程的栈边界，不修改任何状态。
    unsafe {
        let thread = pthread_self();
        let base = pthread_get_stackaddr_np(thread) as usize;
        let size = pthread_get_stacksize_np(thread);
        eprintln!(
            "[Winit] 栈 {tag}: 已用 {} KB / 上限 {} KB",
            base.saturating_sub(here) / 1024,
            size / 1024
        );
    }
}

pub(crate) fn handle_nonuser_event(mtm: MainThreadMarker, event: EventWrapper) {
    {
        use core::sync::atomic::{AtomicUsize, Ordering};
        static N: AtomicUsize = AtomicUsize::new(0);
        let n = N.fetch_add(1, Ordering::Relaxed);
        if n < 4 {
            verse_stack_report("nonuser_event");
        }
    }
    handle_nonuser_events(mtm, std::iter::once(event))
}''',
     "诊断：打印主线程栈用量（iOS 主线程只有 1MB，Renderer::new 会踩栈保护页）"),
    (HZ_LOADING_WIN,
     r'''use super::*;''',
     r'''use super::*;

/// iOS 主线程栈只有 1MB：实测进入 `Renderer::new` 之前主线程已用 685KB、只剩 323KB，
/// 而 `Renderer::new` 的协程状态比这更大 —— 连「构造 future」这一步都会踩爆栈保护页
/// （崩溃报告是 KERN_PROTECTION_FAILURE）。装箱没用（临时值照样落在栈上），
/// 所以「构造 + 驱动」整段都放到 32MB 栈的临时线程里做。
///
/// 用法必须是 `block_on_big_stack(|| pollster::block_on(Renderer::new(..)))`：
/// future 会借用调用处的临时值，所以 block_on 必须在闭包体内完成。
///
/// 这里用裸指针把闭包和结果搬过线程边界：线程闭包只捕获一个 `usize`，
/// 天然满足 `Send + 'scope`，从而绕开 `Renderer`/Metal 句柄不满足 `Send`
/// 以及借用无法满足 `'static` 的问题。
/// 安全性：主线程阻塞在 `join` 上，作用域结束前线程已退出，不存在真正的并发访问。
struct VerseJob<F, T> {
    make: Option<F>,
    out: Option<T>,
}

/// `make` 里要包含 `pollster::block_on(..)`：线程闭包返回的是最终值，不是 future。
fn block_on_big_stack<F, T>(make: F) -> T
where
    F: FnOnce() -> T,
{
    eprintln!("[Renderer] 在 32MB 栈线程上构造并驱动渲染器");
    let mut job = VerseJob::<F, T> { make: Some(make), out: None };
    let addr = (&mut job as *mut VerseJob<F, T>) as usize;
    std::thread::scope(|scope| {
        std::thread::Builder::new()
            .stack_size(32 * 1024 * 1024)
            .spawn_scoped(scope, move || {
                // SAFETY: 该作用域内只有本线程访问这块数据，join 之后才会读结果。
                let job = unsafe { &mut *(addr as *mut VerseJob<F, T>) };
                let make = job.make.take().expect("渲染任务被重复执行");
                job.out = Some(make());
            })
            .expect("启动渲染线程失败")
            .join()
            .expect("渲染线程 panic");
    });
    job.out.take().expect("渲染线程未产出结果")
}''',
     "iOS 主线程栈只有 1MB，把 Renderer::new 放到 32MB 栈的线程上构造+驱动"),
    (HZ_LOADING_WIN,
     r'''    let mut renderer = pollster::block_on(Renderer::new(
        window,
        offscreen,
        &assets.pixels.get(),''',
     r'''    let mut renderer = block_on_big_stack(|| pollster::block_on(Renderer::new(
        window,
        offscreen,
        &assets.pixels.get(),''',
     "同上：load 阶段的 loading 渲染器（build_renderer 里的 block_on）"),
    (HZ_LOADING_WIN,
     r'''        shader_pack.frame(),
        display,
    ))?;''',
     r'''        shader_pack.frame(),
        display,
    )))?;''',
     "同上：补上 block_on_big_stack 的右括号（build_renderer 那处）"),
    (HZ_LOADING_WIN,
     r'''    let mut renderer = pollster::block_on(Renderer::new(
        window,
        offscreen,
        &[255, 255, 255, 255],''',
     r'''    let mut renderer = block_on_big_stack(|| pollster::block_on(Renderer::new(
        window,
        offscreen,
        &[255, 255, 255, 255],''',
     "同上：load 阶段的 loading 渲染器（boot 画面那一处 block_on）"),
    (HZ_LOADING_WIN,
     r'''        previous.map(|r| r.display_reading()).unwrap_or_default(),
    ))?;''',
     r'''        previous.map(|r| r.display_reading()).unwrap_or_default(),
    )))?;''',
     "同上：补上 block_on_big_stack 的右括号（boot 画面那处）"),
    # ---- 渲染后端：iOS 只有 Metal ----
    # backend_order 只特殊处理了 macOS，iOS 会落到 `Auto => [VULKAN, GL]`：
    # Vulkan 报「underlying handle is not available」，OpenGL 在 iOS 上根本没有，
    # 于是渲染器永远起不来（日志：trying OpenGL ... 然后卡住）。
    # 这里把 iOS 也归到「wgpu 默认后端」（我们的 horizon-port 只编了 metal feature）。
    (HZ_GFX,
     r'''    if os == "macos" || wgpu_backend {
        return vec![Backends::default()];
    }''',
     r'''    // iOS 与 macOS 一样只有 Metal：wgpu 只编了 metal 后端，
    // 走 Auto 的 [VULKAN, GL] 顺序只会得到「no graphics driver」而渲染器起不来。
    if os == "macos" || os == "ios" || wgpu_backend {
        return vec![Backends::default()];
    }''',
     "iOS 渲染后端固定走 Metal（backend_order 补 ios 分支）"),
    (HZ_GFX,
     r'''        let acquired = if fg {
            None
        } else {
            self.surface.as_ref().map(|s| s.get_current_texture())
        };''',
     r'''        let acquired = if fg {
            None
        } else {
            self.surface.as_ref().map(|s| s.get_current_texture())
        };
        // Verse 诊断：iOS 上「引擎跑到 rest-ready、窗口也在场景里，但屏幕上还是启动器页面」，
        // 必须先知道每帧到底有没有拿到 drawable —— Timeout/Occluded 表示 layer 没有可用
        // drawable（画面永远不更新）；Success 说明在画，问题就在上屏/层级。
        {
            use core::sync::atomic::{AtomicUsize, Ordering};
            static N: AtomicUsize = AtomicUsize::new(0);
            let n = N.fetch_add(1, Ordering::Relaxed);
            if n < 8 || n % 300 == 0 {
                let kind = match &acquired {
                    None => "offscreen",
                    Some(wgpu::CurrentSurfaceTexture::Success(_)) => "success",
                    Some(wgpu::CurrentSurfaceTexture::Suboptimal(_)) => "suboptimal",
                    Some(wgpu::CurrentSurfaceTexture::Timeout) => "timeout",
                    Some(wgpu::CurrentSurfaceTexture::Occluded) => "occluded",
                    Some(wgpu::CurrentSurfaceTexture::Outdated) => "outdated",
                    Some(wgpu::CurrentSurfaceTexture::Lost) => "lost",
                    Some(_) => "other",
                };
                eprintln!(
                    "[Gfx] 第 {n} 帧 acquire={kind} surface={}x{}",
                    self.config.width, self.config.height
                );
            }
        }''',
     "诊断：打印每帧 drawable 获取结果（timeout/occluded 说明画面根本没更新）"),
    (WIT_AS,
     r'''        let screen = window.screen();
        let _: () = unsafe { msg_send![&window, setScreen: ptr::null::<AnyObject>()] };
        window.setScreen(&screen);

        let controller = window.rootViewController();
        window.setRootViewController(None);
        window.setRootViewController(controller.as_deref());

        window.makeKeyAndVisible();''',
     r'''        // 嵌入式宿主（Compose 启动器）里这段「screen dance」是有害的：
        // setScreen(nil) + 把 rootViewController 摘掉再挂回，会把窗口从 UIWindowScene
        // 上摘出去，之后 UIApplication.windows 再也找不到它（实测 2 -> 1），游戏画面永远不显示。
        // 宿主自己的 UIKit 早已初始化完（窗口尺寸/朝向都对），这里直接上屏即可。
        window.makeKeyAndVisible();''',
     "跳过 did_finish_launching 的 screen dance（它会把 winit 窗口摘出场景）"),
    (WIT_AS,
     r'''pub fn handle_wakeup_transition(mtm: MainThreadMarker) {
    let mut this = AppState::get_mut(mtm);''',
     r'''pub fn handle_wakeup_transition(mtm: MainThreadMarker) {
    {
        use core::sync::atomic::{AtomicUsize, Ordering};
        static N: AtomicUsize = AtomicUsize::new(0);
        let n = N.fetch_add(1, Ordering::Relaxed);
        if n < 12 || n % 240 == 0 {
            eprintln!("[Winit] wakeup #{n}");
        }
    }
    let mut this = AppState::get_mut(mtm);''',
     "诊断：run loop 是否每帧唤醒（wakeup 计数）"),
    (WIT_AS,
     r'''pub fn handle_main_events_cleared(mtm: MainThreadMarker) {
    let mut this = AppState::get_mut(mtm);''',
     r'''pub fn handle_main_events_cleared(mtm: MainThreadMarker) {
    {
        use core::sync::atomic::{AtomicUsize, Ordering};
        static N: AtomicUsize = AtomicUsize::new(0);
        let n = N.fetch_add(1, Ordering::Relaxed);
        if n < 12 || n % 240 == 0 {
            eprintln!("[Winit] main_events_cleared #{n}");
        }
    }
    let mut this = AppState::get_mut(mtm);''',
     "诊断：BeforeWaiting 观察者是否真的在跑（CA 提交与重绘都挂在这里）"),
    # ---- 关键：iOS 后端只给「应用主动 request_redraw 过的窗口」发 RedrawRequested ----
    # 引擎日志证明：窗口在场景里、key window、引擎跑到 rest-ready，但渲染器一次都没被调用
    # （连 loading 阶段也没画）。Horizon 的事件循环按安卓后端写，那边 RedrawRequested 是
    # 平台每帧自己发的，iOS 不会 —— 于是永远没有第一帧。这里在没有排队重绘时，
    # 给所有 winit 窗口补一帧 RedrawRequested。
    (WIT_AS,
     r'''    let mut this = AppState::get_mut(mtm);
    let redraw_events: Vec<EventWrapper> = this
        .main_events_cleared_transition()
        .into_iter()
        .map(|window| {
            EventWrapper::StaticEvent(Event::WindowEvent {
                window_id: RootWindowId(window.id()),
                event: WindowEvent::RedrawRequested,
            })
        })
        .collect();
    drop(this);

    handle_nonuser_events(mtm, redraw_events);''',
     r'''    let mut this = AppState::get_mut(mtm);
    let mut redraw_events: Vec<EventWrapper> = this
        .main_events_cleared_transition()
        .into_iter()
        .map(|window| {
            EventWrapper::StaticEvent(Event::WindowEvent {
                window_id: RootWindowId(window.id()),
                event: WindowEvent::RedrawRequested,
            })
        })
        .collect();
    drop(this);

    // Verse：队列为空就给所有 winit 窗口补一帧（见上面的说明）。
    if redraw_events.is_empty() {
        use objc2::ClassType as _;
        let application: Retained<UIApplication> =
            unsafe { objc2::msg_send_id![UIApplication::class(), sharedApplication] };
        #[allow(deprecated)]
        for window in application.windows().iter() {
            if window.is_kind_of::<WinitUIWindow>() {
                // SAFETY: 刚检查过类型，指针就是 WinitUIWindow
                let window = unsafe {
                    let ptr: *const UIWindow = window;
                    let ptr: *const WinitUIWindow = ptr.cast();
                    &*ptr
                };
                redraw_events.push(EventWrapper::StaticEvent(Event::WindowEvent {
                    window_id: RootWindowId(window.id()),
                    event: WindowEvent::RedrawRequested,
                }));
            }
        }
        {
            use core::sync::atomic::{AtomicUsize, Ordering};
            static N: AtomicUsize = AtomicUsize::new(0);
            let n = N.fetch_add(1, Ordering::Relaxed);
            if n < 6 || n % 240 == 0 {
                eprintln!("[Winit] 补发 RedrawRequested 窗口数={}", redraw_events.len());
            }
        }
    }

    handle_nonuser_events(mtm, redraw_events);''',
     "没有排队重绘时给所有 winit 窗口补一帧 RedrawRequested（否则引擎一帧都不画）"),
    (WIT_AS,
     r'''pub(crate) fn queue_gl_or_metal_redraw(mtm: MainThreadMarker, window: Retained<WinitUIWindow>) {
    let mut this = AppState::get_mut(mtm);''',
     r'''pub(crate) fn queue_gl_or_metal_redraw(mtm: MainThreadMarker, window: Retained<WinitUIWindow>) {
    // 诊断：应用到底有没有主动 request_redraw（0 次说明它指望平台每帧自己发）
    {
        use core::sync::atomic::{AtomicUsize, Ordering};
        static N: AtomicUsize = AtomicUsize::new(0);
        let n = N.fetch_add(1, Ordering::Relaxed);
        if n < 6 || n % 600 == 0 {
            eprintln!("[Winit] request_redraw #{n}");
        }
    }
    let mut this = AppState::get_mut(mtm);''',
     "诊断：应用是否主动 request_redraw"),
    (HZ_GFX,
     r'''        crate::sdk_post::capture(frame);''',
     r'''        {
            // 诊断：render 到底有没有被调用（引擎画没画第一帧）
            use core::sync::atomic::{AtomicUsize, Ordering};
            static N: AtomicUsize = AtomicUsize::new(0);
            let n = N.fetch_add(1, Ordering::Relaxed);
            if n < 5 || n % 120 == 0 {
                eprintln!("[Gfx] render 进入 #{n}");
            }
        }
        crate::sdk_post::capture(frame);''',
     "诊断：render 是否被调用（判断引擎有没有出第一帧）"),
    (WIT_WIN,
     r'''        let gl_or_metal_backed =
            view.isKindOfClass(class!(CAMetalLayer)) || view.isKindOfClass(class!(CAEAGLLayer));''',
     r'''        let gl_or_metal_backed =
            view.isKindOfClass(class!(CAMetalLayer)) || view.isKindOfClass(class!(CAEAGLLayer));
        // 诊断：这个判定拿 UIView 去跟 CAMetalLayer 比，正常永远是 false，
        // 于是 request_redraw 只会走 setNeedsDisplay（对 Metal 图层无效）。
        eprintln!("[Winit] gl_or_metal_backed={gl_or_metal_backed}");''',
     "诊断：gl_or_metal_backed 判定结果（false 表示 request_redraw 走的是无效的 setNeedsDisplay）"),
    (WIT_WIN,
     r'''        if self.gl_or_metal_backed {
            let mtm = MainThreadMarker::new().unwrap();''',
     r'''        // Verse：这个判定拿 UIView 去比 CAMetalLayer，永远是 false，于是 request_redraw 只调用
        // 对 Metal 图层毫无作用的 setNeedsDisplay，RedrawRequested 永远不来 —— 引擎走到
        // rest-ready 却一帧都没画（日志里 [Gfx] render 一次都没有）。这里改成默认走 GPU 重绘队列。
        let gl_or_metal_backed = self.gl_or_metal_backed
            || std::env::var_os("VERSE_KEEP_SETNEEDS_DISPLAY").is_none();
        if gl_or_metal_backed {
            let mtm = MainThreadMarker::new().unwrap();''',
     "request_redraw 不再信任 gl_or_metal_backed，一律排队 GPU 重绘"),
    (WIT_AS,
     r'''                handler.handle_event(event)''',
     r'''                {
                    // 诊断：winit 是否真的把 RedrawRequested 派发给了应用回调
                    if event.is_redraw() {
                        use core::sync::atomic::{AtomicUsize, Ordering};
                        static N: AtomicUsize = AtomicUsize::new(0);
                        let n = N.fetch_add(1, Ordering::Relaxed);
                        if n < 6 || n % 600 == 0 {
                            eprintln!("[Winit] 派发 RedrawRequested #{n}");
                        }
                    }
                }
                handler.handle_event(event)''',
     "诊断：确认 RedrawRequested 是否派发到应用回调"),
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
            print(f"::error title=ios patch::pattern not found in {rel}: {old[:80]}")
            failed = True
            continue
        path.write_text(text.replace(old, new, 1))
        print(f"patched {rel}: {why}")
    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
