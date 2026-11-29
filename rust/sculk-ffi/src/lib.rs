//! sculk 的 C ABI 封装：给 iOS 壳提供建房 / 加入 / 停止 / 状态查询。
//!
//! 设计：
//! - 全局唯一 tokio 多线程 runtime + `TunnelService`；
//! - `sculk_host` / `sculk_join` 阻塞等待隧道进入 Active（供 ObjC 在后台队列调用）；
//! - 状态查询无阻塞，返回 `\t` 分隔的字段，Kotlin 侧直接 split；
//! - 过程事件写入有界队列，由 `sculk_take_events` 取出展示。

use std::ffi::{CStr, CString};
use std::os::raw::c_char;
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::sync::{Mutex, OnceLock};
use std::time::{Duration, Instant};

use sculk::tunnel::{
    HostOptions, JoinOptions, JoinUri, LocalPort, TunnelEvent, TunnelMode, TunnelPhase,
    TunnelService, TunnelUpdate,
};
use tokio::runtime::Runtime;

struct Global {
    runtime: Runtime,
    service: TunnelService,
}

static GLOBAL: OnceLock<Global> = OnceLock::new();
static EVENTS: OnceLock<Mutex<Vec<String>>> = OnceLock::new();
static LAST_URI: OnceLock<Mutex<Option<String>>> = OnceLock::new();
static LAST_ERROR: OnceLock<Mutex<Option<String>>> = OnceLock::new();

fn events() -> &'static Mutex<Vec<String>> {
    EVENTS.get_or_init(|| Mutex::new(Vec::new()))
}

fn last_uri() -> &'static Mutex<Option<String>> {
    LAST_URI.get_or_init(|| Mutex::new(None))
}

fn last_error() -> &'static Mutex<Option<String>> {
    LAST_ERROR.get_or_init(|| Mutex::new(None))
}

fn push_event(line: String) {
    let mut queue = events().lock().unwrap();
    if queue.len() >= 80 {
        queue.remove(0);
    }
    queue.push(line);
}

fn set_last_error(error: Option<String>) {
    *last_error().lock().unwrap() = error;
}

fn current_error() -> String {
    last_error().lock().unwrap().clone().unwrap_or_default()
}

fn to_c(value: String) -> *mut c_char {
    CString::new(value)
        .unwrap_or_else(|_| CString::new("").unwrap())
        .into_raw()
}

fn format_event(event: TunnelEvent) -> Option<String> {
    Some(match event {
        TunnelEvent::Connected => "已连接房主".to_string(),
        TunnelEvent::Disconnected { reason } => format!("连接断开：{reason}"),
        TunnelEvent::Reconnecting { attempt } => format!("正在重连（第 {attempt} 次）"),
        TunnelEvent::Reconnected => "重连成功".to_string(),
        TunnelEvent::Error { message, .. } => format!("错误：{message}"),
        other => format!("{:?}", other),
    })
}

fn global() -> &'static Global {
    GLOBAL.get_or_init(|| {
        let runtime = tokio::runtime::Builder::new_multi_thread()
            .worker_threads(2)
            .enable_all()
            .build()
            .expect("failed to create tokio runtime");
        let service = TunnelService::new();
        {
            let service = service.clone();
            runtime.spawn(async move {
                let mut subscription = service.subscribe();
                while let Some(update) = subscription.recv().await {
                    if let TunnelUpdate::Event(event) = update {
                        if let Some(line) = format_event(event) {
                            push_event(line);
                        }
                    }
                }
            });
        }
        Global { runtime, service }
    })
}

/// 建房：返回可分享的 sculk:// 联机码；失败返回 NULL，错误用 `sculk_last_error` 获取。
/// 该调用会阻塞到隧道就绪（最长约 45 秒），请在后台队列调用。
#[no_mangle]
pub extern "C" fn sculk_host(mc_port: u16) -> *mut c_char {
    let result = catch_unwind(AssertUnwindSafe(|| {
        let global = global();
        let service = global.service.clone();
        global.runtime.block_on(async move {
            service
                .start_host(HostOptions::new(mc_port))
                .await
                .map_err(|error| error.to_string())?;
            let deadline = Instant::now() + Duration::from_secs(45);
            loop {
                let status = service.status();
                if status.state.phase == TunnelPhase::Active {
                    if let Some(uri) = status.state.join_uri.as_ref() {
                        if let Ok(text) = uri.expose_secret_uri() {
                            return Ok(text);
                        }
                    }
                }
                if Instant::now() >= deadline {
                    return Err("等待隧道就绪超时，请检查网络后重试".to_string());
                }
                tokio::time::sleep(Duration::from_millis(150)).await;
            }
        })
    }));
    match result {
        Ok(Ok(uri)) => {
            set_last_error(None);
            *last_uri().lock().unwrap() = Some(uri.clone());
            push_event("隧道已创建，把联机码发给好友".to_string());
            to_c(uri)
        }
        Ok(Err(error)) => {
            set_last_error(Some(error));
            std::ptr::null_mut()
        }
        Err(_) => {
            set_last_error(Some("隧道内核异常".to_string()));
            std::ptr::null_mut()
        }
    }
}

/// 加入好友的隧道：返回本地监听地址（如 127.0.0.1:25565），失败返回 NULL。
/// `local_port` 传 0 表示自动分配。
#[no_mangle]
pub extern "C" fn sculk_join(uri: *const c_char, local_port: u16) -> *mut c_char {
    if uri.is_null() {
        set_last_error(Some("联机码为空".to_string()));
        return std::ptr::null_mut();
    }
    let join_text = unsafe { CStr::from_ptr(uri) }
        .to_string_lossy()
        .trim()
        .to_string();
    let result = catch_unwind(AssertUnwindSafe(|| {
        let global = global();
        let service = global.service.clone();
        global.runtime.block_on(async move {
            let join_uri: JoinUri = join_text
                .parse()
                .map_err(|error| format!("联机码无效：{error}"))?;
            let port = if local_port == 0 {
                LocalPort::Auto
            } else {
                LocalPort::Fixed(
                    std::num::NonZeroU16::new(local_port)
                        .ok_or_else(|| "本地端口无效".to_string())?,
                )
            };
            service
                .start_join(JoinOptions::new(join_uri).local_port(port))
                .await
                .map_err(|error| error.to_string())?;
            let deadline = Instant::now() + Duration::from_secs(60);
            loop {
                let status = service.status();
                if status.state.phase == TunnelPhase::Active {
                    if let Some(addr) = status.state.local_addr {
                        return Ok(addr.to_string());
                    }
                }
                if Instant::now() >= deadline {
                    return Err("连接房主超时，请确认联机码有效且网络可用".to_string());
                }
                tokio::time::sleep(Duration::from_millis(150)).await;
            }
        })
    }));
    match result {
        Ok(Ok(address)) => {
            set_last_error(None);
            push_event(format!("隧道已连接，本地地址 {address}"));
            to_c(address)
        }
        Ok(Err(error)) => {
            set_last_error(Some(error));
            std::ptr::null_mut()
        }
        Err(_) => {
            set_last_error(Some("隧道内核异常".to_string()));
            std::ptr::null_mut()
        }
    }
}

/// 停止当前隧道（空闲时为空操作）。
#[no_mangle]
pub extern "C" fn sculk_stop() {
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let global = global();
        let service = global.service.clone();
        let _ = global.runtime.block_on(async move { service.shutdown().await });
        *last_uri().lock().unwrap() = None;
        set_last_error(None);
        push_event("隧道已停止".to_string());
    }));
}

/// 状态查询：phase \t mode \t uri \t local_addr \t error \t peers。
#[no_mangle]
pub extern "C" fn sculk_state() -> *mut c_char {
    let result = catch_unwind(AssertUnwindSafe(|| {
        let global = global();
        let status = global.service.status();
        let phase = match status.state.phase {
            TunnelPhase::Idle => "idle",
            TunnelPhase::Starting => "starting",
            TunnelPhase::Active => "active",
            TunnelPhase::Stopping => "stopping",
            _ => "idle",
        };
        let mode = match status.state.mode {
            Some(TunnelMode::Host) => "host",
            Some(TunnelMode::Join) => "join",
            _ => "",
        };
        let uri = if mode == "host" {
            status
                .state
                .join_uri
                .as_ref()
                .and_then(|uri| uri.expose_secret_uri().ok())
                .or_else(|| last_uri().lock().unwrap().clone())
                .unwrap_or_default()
        } else {
            String::new()
        };
        let local = status
            .state
            .local_addr
            .map(|addr| addr.to_string())
            .unwrap_or_default();
        let peers = status.connections.iter().filter(|item| item.alive).count();
        format!(
            "{}\t{}\t{}\t{}\t{}\t{}",
            phase,
            mode,
            uri.replace('\t', " ").replace('\n', " "),
            local,
            current_error().replace('\t', " ").replace('\n', " "),
            peers
        )
    }));
    match result {
        Ok(state) => to_c(state),
        Err(_) => to_c("idle\t\t\t\t隧道内核异常\t0".to_string()),
    }
}

/// 取走累计的过程事件（换行分隔），取走后清空。
#[no_mangle]
pub extern "C" fn sculk_take_events() -> *mut c_char {
    let result = catch_unwind(AssertUnwindSafe(|| {
        let mut queue = events().lock().unwrap();
        let joined = queue.join("\n");
        queue.clear();
        joined
    }));
    match result {
        Ok(text) => to_c(text),
        Err(_) => to_c(String::new()),
    }
}

/// 最近一次错误信息（无错误时为空串）。
#[no_mangle]
pub extern "C" fn sculk_last_error() -> *mut c_char {
    to_c(current_error())
}

/// 释放本库返回的字符串。
#[no_mangle]
pub extern "C" fn sculk_free_string(ptr: *mut c_char) {
    if !ptr.is_null() {
        unsafe {
            let _ = CString::from_raw(ptr);
        }
    }
}
