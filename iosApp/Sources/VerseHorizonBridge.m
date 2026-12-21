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

static NSString *const kVerseHostRequest = @"VerseHostRequest";
static NSString *const kEngineVersionKey = @"verse.horizon.engine";
static NSString *const kHomeKey = @"verse.horizon.home";
static NSString *const kStatusKey = @"verse.horizon.status";
static NSString *const kReadyKey = @"verse.horizon.ready";

/// 派生包（4MB）主地址：官网静态托管，国内直连；引擎也会优先用 home/horizon-derived.zip
static NSString *const kDerivedUrl = @"https://verselauncher.cn/download/horizon-derived.zip";

@interface VerseHorizonBridge : NSObject
+ (instancetype)shared;
- (void)handleRequest:(NSNotification *)notification;
@end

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
        NSLog(@"[Horizon] 开始准备 home=%@ pack=%@", home, url);
        horizon_ios_prepare(home.fileSystemRepresentation, url.UTF8String);
    } else if ([action isEqualToString:@"horizon.start"]) {
        NSString *home = info[@"home"];
        if (![home isKindOfClass:NSString.class] || home.length == 0) {
            home = [self defaultHome];
        }
        [NSUserDefaults.standardUserDefaults setObject:home forKey:kHomeKey];
        dispatch_async(dispatch_get_main_queue(), ^{
            [self presentAndStart:home];
        });
    }
}

/// 先铺一块宿主层，再进游戏循环：Horizon 自己会创建/接管窗口并绘制画面
- (void)presentAndStart:(NSString *)home {
    [NSFileManager.defaultManager createDirectoryAtPath:home
                            withIntermediateDirectories:YES
                                             attributes:nil
                                                  error:nil];
    UIWindow *window = UIApplication.sharedApplication.windows.firstObject;
    UIViewController *root = window.rootViewController;
    if (root == nil) {
        NSLog(@"[Horizon] 没有可用的 rootViewController，无法启动");
        return;
    }
    UIViewController *host = [UIViewController new];
    host.view.backgroundColor = UIColor.blackColor;
    host.modalPresentationStyle = UIModalPresentationFullScreen;
    [root presentViewController:host animated:YES completion:^{
        // 让宿主先上屏一帧再进游戏循环，避免黑屏瞬间被后续绘制打断
        dispatch_after(dispatch_time(DISPATCH_TIME_NOW, (int64_t)(0.35 * NSEC_PER_SEC)),
                       dispatch_get_main_queue(), ^{
            NSLog(@"[Horizon] 进入游戏循环 home=%@", home);
            NSString *engine = [NSString stringWithUTF8String:horizon_ios_version()];
            if (engine.length == 0) {
                NSLog(@"[Horizon] 引擎未链接");
                return;
            }
            int code = horizon_ios_start(home.fileSystemRepresentation);
            NSLog(@"[Horizon] 游戏循环结束 code=%d", code);
        });
    }];
}

@end
