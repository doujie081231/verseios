//
//  VerseHorizonBridge.m
//  Rust 版（Horizon）引擎的 iOS 入口。
//
//  Kotlin 侧通过 `VerseHostRequest` 通知发请求（与其它平台能力同一套桥），
//  这里把请求翻译成对静态库 libhorizon_ios.a 的 C 调用：
//    - horizon.engine ：把引擎版本写进 NSUserDefaults，供「Rust 版」卡片显示
//    - horizon.start  ：present 一个黑底宿主 VC，然后在主线程进入 Horizon 的游戏循环
//
//  iOS 上 winit 要求事件循环在主线程创建并运行，所以 horizon_ios_start 会一直阻塞，
//  直到玩家退出游戏；期间界面完全由 Horizon 自己绘制，不回到 Compose。
//

#import <Foundation/Foundation.h>
#import <UIKit/UIKit.h>

// horizon-port/src/lib.rs 导出的 C 入口
extern int horizon_ios_start(const char *home);
extern int horizon_ios_prepare(const char *home, const char *derivedUrl);
extern const char *horizon_ios_status(void);
extern int horizon_ios_ready(const char *home);
extern const char *horizon_ios_version(void);
/// winit 导出：游戏窗口不在场景里时，把它的视图嵌进宿主窗口（见 ios_patches.py）。
extern int verse_ios_attach_game_view(void);

static NSString *const kVerseHostRequest = @"VerseHostRequest";
static NSString *const kEngineVersionKey = @"verse.horizon.engine";
static NSString *const kHomeKey = @"verse.horizon.home";
static NSString *const kStatusKey = @"verse.horizon.status";
static NSString *const kReadyKey = @"verse.horizon.ready";

/// 派生包（4MB）主地址：官网静态托管，国内直连；引擎也会优先用 home/horizon-derived.zip
static NSString *const kDerivedUrl = @"https://verselauncher.cn/download/horizon-derived.zip";

/// 打印当前所有 UIWindow 的关键状态，并在 winit 窗口「存在但没显示」时强制提到最前。
/// 排查依据：引擎日志已经跑到 rest-ready，但界面上仍是启动器页 —— 说明窗口没上屏。
/// （每次点击后还会由 1 秒心跳定时器持续调用，见 presentAndStart:）
static void verseInspectAndRaiseWindows(NSString *tag) {
    UIApplication *app = UIApplication.sharedApplication;
    NSMutableArray<UIWindow *> *windows = [NSMutableArray arrayWithArray:app.windows];
    // iOS 13+ 场景化 App：UIApplication.windows 经常拿不到宿主额外挂的窗口，
    // 必须把各 UIWindowScene 的 windows 也并进来（实测 winit 窗口一度只剩它自己能拿到）。
    for (UIScene *scene in app.connectedScenes) {
        if (![scene isKindOfClass:UIWindowScene.class]) {
            continue;
        }
        for (UIWindow *extra in ((UIWindowScene *)scene).windows) {
            if (![windows containsObject:extra]) {
                [windows addObject:extra];
            }
        }
    }
    NSLog(@"[Horizon] %@ windows=%lu key=%@", tag, (unsigned long)windows.count,
          NSStringFromClass(app.keyWindow.class));
    for (UIWindow *window in windows) {
        NSLog(@"[Horizon]   %@ frame=%@ hidden=%d level=%.0f scene=%@",
              NSStringFromClass(window.class), NSStringFromCGRect(window.frame),
              window.isHidden, window.windowLevel, window.windowScene);
        if (![NSStringFromClass(window.class) containsString:@"Winit"]) {
            continue;
        }
        if (window.isHidden || window.frame.size.width < 1 || window.frame.size.height < 1) {
            window.hidden = NO;
        }
        [window makeKeyAndVisible];
        NSLog(@"[Horizon]   已强制上屏 winit 窗口");
    }
}

@interface VerseHorizonBridge : NSObject
+ (instancetype)shared;
- (void)handleRequest:(NSNotification *)notification;
@end

/// 入口重入闸门：horizon_ios_start 永不返回（内部是嵌套 CFRunLoopRun），
/// 一旦被重复触发，第二次调用会嵌进第一次的 run loop 里，整条 Rust 调用链翻倍，
/// 1MB 主线程栈必然溢出（崩溃报告里 horizon_ios_start 出现两层）。
/// 用户连点卡片、或 Compose 重复发请求时都会踩到，所以这里只允许进入一次。
static BOOL gHorizonStarting = NO;

@implementation VerseHorizonBridge

+ (instancetype)shared {
    static VerseHorizonBridge *shared = nil;
    static dispatch_once_t once;
    dispatch_once(&once, ^{
        shared = [VerseHorizonBridge new];
    });
    return shared;
}

+ (void)load {
    [NSNotificationCenter.defaultCenter addObserver:[self shared]
                                           selector:@selector(handleRequest:)
                                               name:kVerseHostRequest
                                             object:nil];
    // 引擎随包收编时把版本号备好，页面打开即可读到（不必等一次请求）
    [NSUserDefaults.standardUserDefaults setObject:@(horizon_ios_version())
                                            forKey:kEngineVersionKey];
    // 派生数据是否已就绪：页面据此决定「下载 / 已安装」
    NSString *home = [[self shared] defaultHome];
    [NSUserDefaults.standardUserDefaults setObject:@(horizon_ios_ready(home.fileSystemRepresentation) == 1)
                                            forKey:kReadyKey];
}

/// 游戏主目录：与 Java 版同一个游戏根下的 `horizon/`（版本准备流程往里写派生数据与 26.3 文件）
- (NSString *)defaultHome {
    const char *gameDir = getenv("GAME_DIR");
    NSString *root = gameDir ? @(gameDir) : NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, YES).firstObject;
    return [root stringByAppendingPathComponent:@"horizon"];
}

/// 把随包内置的 horizon-derived.zip 铺到 home 下；返回 YES 表示本地已有可直接用的包。
- (BOOL)ensureBundledDerivedPack:(NSString *)home {
    NSFileManager *fm = NSFileManager.defaultManager;
    NSString *dest = [home stringByAppendingPathComponent:@"horizon-derived.zip"];
    // 已存在且大小与内置一致就复用；残缺包要先删，否则引擎每次解包都会报缺文件
    NSNumber *bundledSize = nil;
    NSString *bundled = [NSBundle.mainBundle pathForResource:@"horizon-derived" ofType:@"zip" inDirectory:@"horizon"];
    if (bundled == nil) {
        bundled = [NSBundle.mainBundle pathForResource:@"horizon-derived" ofType:@"zip"];
    }
    if (bundled == nil) {
        return [fm fileExistsAtPath:dest];
    }
    bundledSize = [fm attributesOfItemAtPath:bundled error:nil][NSFileSize];
    NSDictionary *existing = [fm attributesOfItemAtPath:dest error:nil];
    if (existing != nil && [existing[NSFileSize] isEqualToNumber:bundledSize]) {
        return YES;
    }
    if (existing != nil) {
        [fm removeItemAtPath:dest error:nil];
    }
    NSError *error = nil;
    BOOL ok = [fm copyItemAtPath:bundled toPath:dest error:&error];
    if (!ok) {
        NSLog(@"[Horizon] 内置派生包拷贝失败: %@", error.localizedDescription);
        return NO;
    }
    NSLog(@"[Horizon] 已铺好内置派生包 %@ (%@ B)", dest, bundledSize);
    return YES;
}

- (void)handleRequest:(NSNotification *)notification {
    NSDictionary *info = notification.userInfo ?: @{};
    NSString *action = info[@"action"];
    if (![action isKindOfClass:NSString.class]) {
        return;
    }
    if ([action isEqualToString:@"horizon.engine"]) {
        [NSUserDefaults.standardUserDefaults setObject:@(horizon_ios_version())
                                                forKey:kEngineVersionKey];
    } else if ([action isEqualToString:@"horizon.status"]) {
        const char *status = horizon_ios_status();
        [NSUserDefaults.standardUserDefaults setObject:(status ? @(status) : @"")
                                                forKey:kStatusKey];
    } else if ([action isEqualToString:@"horizon.ready"]) {
        NSString *home = info[@"home"];
        if (![home isKindOfClass:NSString.class] || home.length == 0) {
            home = [self defaultHome];
        }
        [NSUserDefaults.standardUserDefaults setObject:@(horizon_ios_ready(home.fileSystemRepresentation) == 1)
                                                forKey:kReadyKey];
    } else if ([action isEqualToString:@"horizon.prepare"]) {
        NSString *home = info[@"home"];
        if (![home isKindOfClass:NSString.class] || home.length == 0) {
            home = [self defaultHome];
        }
        NSString *url = info[@"url"];
        if (![url isKindOfClass:NSString.class] || url.length == 0) {
            url = kDerivedUrl;
        }
        [NSUserDefaults.standardUserDefaults setObject:home forKey:kHomeKey];
        [NSFileManager.defaultManager createDirectoryAtPath:home
                                withIntermediateDirectories:YES
                                                 attributes:nil
                                                      error:nil];
        // 派生包优先用随包内置那份（与安卓 assets/horizon 一致）：
        // 官网直连在国内经常只下到几百 KB 就停住，且 Rust 侧没有超时，会一直卡在「解包派生数据」。
        BOOL local = [self ensureBundledDerivedPack:home];
        NSLog(@"[Horizon] 开始准备 home=%@ pack=%@", home, local ? @"(随包内置)" : url);
        // 本地已有 zip 时传空串，让引擎只认 home/horizon-derived.zip，不再联网
        horizon_ios_prepare(home.fileSystemRepresentation, local ? "" : url.UTF8String);
    } else if ([action isEqualToString:@"horizon.start"]) {
        NSString *home = info[@"home"];
        if (![home isKindOfClass:NSString.class] || home.length == 0) {
            home = [self defaultHome];
        }
        [NSUserDefaults.standardUserDefaults setObject:home forKey:kHomeKey];
        @synchronized (self) {
            if (gHorizonStarting) {
                NSLog(@"[Horizon] 已在启动/运行中，忽略重复的 start 请求");
                return;
            }
            gHorizonStarting = YES;
        }
        // 关键：不能把 horizon_ios_start 放进 dispatch 主队列的 block 里执行。
        // 主队列在「正在跑该队列的一个 block」期间不会再次被抽取，而 horizon_ios_start
        // 进去就再也不返回（内部是嵌套的 CFRunLoopRun），于是我们后面补发的生命周期通知
        // 永远排不出去 —— winit 停在 Launching 状态，既没有窗口也没有渲染，界面表现为冻结。
        // 改成让主 run loop 自己来执行这个 block（runloop 的 blocks 阶段，不在 dispatch 抽取中），
        // 之后的嵌套 CFRunLoopRun 才能正常把主队列里的通知块抽出来。
        NSLog(@"[Horizon] 调度进入游戏循环（CFRunLoopPerformBlock）home=%@", home);
        CFRunLoopPerformBlock(CFRunLoopGetMain(), kCFRunLoopCommonModes, ^{
            [self presentAndStart:home];
        });
        CFRunLoopWakeUp(CFRunLoopGetMain());
    }
}

/// 直接在主线程进入游戏循环：winit 已被补丁改成「嵌入式」，
/// 会自己创建游戏窗口并发 Resumed，这里不需要再铺一层黑底宿主 VC（会盖住游戏画面）。
- (void)presentAndStart:(NSString *)home {
    [NSFileManager.defaultManager createDirectoryAtPath:home
                            withIntermediateDirectories:YES
                                             attributes:nil
                                                  error:nil];
    NSString *engine = [NSString stringWithUTF8String:horizon_ios_version()];
    if (engine.length == 0) {
        NSLog(@"[Horizon] 引擎未链接");
        return;
    }
    NSLog(@"[Horizon] 进入游戏循环 home=%@", home);
    // 每秒打一次心跳：能打出 tick 就说明主 run loop 还在正常迭代（嵌套 CFRunLoopRun 没把
    // 主队列/定时器饿死）。同时每秒尝试把 winit 窗口提到最前，防止它建出来后仍是隐藏的。
    __block NSUInteger tick = 0;
    NSTimer *heartbeat = [NSTimer timerWithTimeInterval:1.0
                                                repeats:YES
                                                  block:^(NSTimer *timer) {
        tick += 1;
        // winit 的 UIWindow 在启动器里上屏 1 秒后就会脱离场景（实测 2 -> 1），
        // 所以每秒看一次：一旦不在场景里，就把游戏视图嵌进宿主窗口。
        int attach = verse_ios_attach_game_view();
        if (attach != 1) {
            NSLog(@"[Horizon] tick %lu 游戏视图嵌入=%d", (unsigned long)tick, attach);
        }
        if (tick <= 12 || tick % 15 == 0) {
            verseInspectAndRaiseWindows([NSString stringWithFormat:@"tick %lu", (unsigned long)tick]);
        }
    }];
    [NSRunLoop.mainRunLoop addTimer:heartbeat forMode:NSRunLoopCommonModes];
    // 宿主 App 的 didFinishLaunching / didBecomeActive 早已发过，winit 的观察者收不到：
    // 必须在 start 之前把「补发」排进主队列，start 里 CFRunLoop 开跑后才会派发。
    // 关键点：异步派发让 App::resumed → Renderer::new 跑在一个新的主队列 block 上，
    // 栈很浅；若同步 post，渲染器初始化会嵌在通知回调里，直接踩爆主线程栈保护页。
    dispatch_async(dispatch_get_main_queue(), ^{
        NSNotificationCenter *center = NSNotificationCenter.defaultCenter;
        UIApplication *app = UIApplication.sharedApplication;
        [center postNotificationName:UIApplicationDidFinishLaunchingNotification object:app];
        [center postNotificationName:UIApplicationDidBecomeActiveNotification object:app];
        // 窗口创建后分别在第 2 秒、第 8 秒检查一次，必要时强制上屏
        for (NSNumber *delay in @[@2.0, @8.0]) {
            dispatch_after(dispatch_time(DISPATCH_TIME_NOW,
                                         (int64_t)(delay.doubleValue * NSEC_PER_SEC)),
                           dispatch_get_main_queue(), ^{
                verseInspectAndRaiseWindows([NSString stringWithFormat:@"windows @%.0fs", delay.doubleValue]);
            });
        }
    });
    int code = horizon_ios_start(home.fileSystemRepresentation);
    NSLog(@"[Horizon] 游戏循环结束 code=%d", code);
    @synchronized (self) {
        gHorizonStarting = NO;
    }
}

@end
