#import <UIKit/UIKit.h>

#import "AFNetworking.h"
#import "LauncherNavigationController.h"
#import "LauncherPreferences.h"
#import "MinecraftResourceDownloadTask.h"
#import "PLProfiles.h"
#import "authenticator/BaseAuthenticator.h"
#import "ios_uikit_bridge.h"
#import "utils.h"

// 定义在 UIKit+hook.m
extern __weak UIWindow *mainWindow;

static NSString *const kVerseEngineLaunchNotification = @"VerseEngineLaunch";
static NSString *const kVerseEngineInstallNotification = @"VerseEngineInstall";
static NSString *const kVerseEngineStateNotification = @"VerseEngineState";

/// 按版本号选择渲染器：≤1.16 与 a/b 旧版走 gl4es，其余走 ANGLE（auto）
static NSString *verseRendererForVersion(NSString *versionId) {
    if (![versionId isKindOfClass:NSString.class] || versionId.length == 0) {
        return @"auto";
    }
    if ([versionId hasPrefix:@"a"] || [versionId hasPrefix:@"b"]) {
        return @"libgl4es_114.dylib";
    }
    if ([versionId hasPrefix:@"1."]) {
        NSArray<NSString *> *parts = [versionId componentsSeparatedByString:@"."];
        if (parts.count >= 2) {
            NSInteger minor = [parts[1] integerValue];
            if (minor > 0 && minor <= 16) {
                return @"libgl4es_114.dylib";
            }
        }
    }
    return @"auto";
}

/// Compose UI 与 Amethyst 引擎之间的窄桥：
/// 只负责「准备账户/实例 → 下载安装 → 等 JIT → 交给 SurfaceViewController 启动 JVM」，
/// 不含任何启动器界面，页面仍由共享 Compose UI 绘制。
@interface VerseEngineBridge : NSObject

@property(nonatomic) MinecraftResourceDownloadTask *task;
@property(nonatomic, copy) NSString *pendingVersionId;
/// YES：下载完成后直接启动游戏；NO：只安装，安装完成后通知 Compose 更新当前版本
@property(nonatomic) BOOL launchAfterInstall;
/// 是否正在 KVO 观察进度，避免重复移除导致崩溃
@property(nonatomic) BOOL observingProgress;

+ (instancetype)sharedBridge;

@end

@implementation VerseEngineBridge

+ (instancetype)sharedBridge {
    static VerseEngineBridge *bridge;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        bridge = [VerseEngineBridge new];
    });
    return bridge;
}

+ (void)load {
    // Compose 侧通过通知发起启动，避免 Kotlin/Native 直接依赖 App 内 ObjC 符号
    [NSNotificationCenter.defaultCenter addObserver:[self sharedBridge]
                                           selector:@selector(handleLaunchNotification:)
                                               name:kVerseEngineLaunchNotification
                                             object:nil];
    [NSNotificationCenter.defaultCenter addObserver:[self sharedBridge]
                                           selector:@selector(handleInstallNotification:)
                                               name:kVerseEngineInstallNotification
                                             object:nil];
}

- (void)postState:(NSString *)state message:(NSString *)message progress:(double)progress {
    [self postState:state message:message progress:progress extra:nil];
}

- (void)postState:(NSString *)state message:(NSString *)message progress:(double)progress extra:(NSDictionary *)extra {
    NSMutableDictionary *userInfo = [@{@"state": state, @"progress": @(progress)} mutableCopy];
    if (message.length > 0) {
        userInfo[@"message"] = message;
    }
    if (extra.count > 0) {
        [userInfo addEntriesFromDictionary:extra];
    }
    dispatch_async(dispatch_get_main_queue(), ^{
        [NSNotificationCenter.defaultCenter postNotificationName:kVerseEngineStateNotification
                                                          object:nil
                                                        userInfo:userInfo];
    });
}

- (void)handleLaunchNotification:(NSNotification *)notification {
    id target = notification.object;
    if (![target isKindOfClass:NSString.class] || [target length] == 0) {
        return;
    }
    dispatch_async(dispatch_get_main_queue(), ^{
        self.launchAfterInstall = YES;
        [self installVersion:(NSString *)target];
    });
}

- (void)handleInstallNotification:(NSNotification *)notification {
    id target = notification.object;
    if (![target isKindOfClass:NSString.class] || [target length] == 0) {
        return;
    }
    dispatch_async(dispatch_get_main_queue(), ^{
        self.launchAfterInstall = NO;
        [self installVersion:(NSString *)target];
    });
}

- (void)installVersion:(NSString *)versionId {
    self.pendingVersionId = versionId;
    [self postState:@"preparing" message:nil progress:0];

    // SurfaceViewController 取 BaseAuthenticator.current.authData[@"username"]，
    // 未登录时兜底一个离线账户，避免启动链取到 nil。
    if (BaseAuthenticator.current == nil) {
        LocalAuthenticator *auth = [[LocalAuthenticator alloc] initWithInput:@"Player"];
        [auth loginWithCallback:^(id status, BOOL success) {}];
    }

    // 新版正式版/快照需要 Java 25，注册为内置运行时（缺失时 JavaLauncher 会报无可用运行时）
    NSMutableDictionary *javaHomes = [getPrefObject(@"java.java_homes") mutableCopy];
    if (javaHomes != nil && javaHomes[@"25"] == nil) {
        javaHomes[@"25"] = @"internal";
        setPrefObject(@"java.java_homes", javaHomes);
    }

    // 默认内存：Amethyst 在无 memorystatus 权限时按 25% 物理内存分配（3GB 设备约 768MB），
    // 现代版本容易 OOM。这里改为 35%、限制在 768–1536MB，只改一次，之后用户可覆盖。
    if (getPrefBool(@"java.auto_ram")) {
        NSInteger physicalMB = (NSInteger)(NSProcessInfo.processInfo.physicalMemory / (1024 * 1024));
        NSInteger target = (NSInteger)(physicalMB * 0.35);
        target = MAX(768, MIN(1536, target));
        setPrefBool(@"java.auto_ram", NO);
        setPrefInt(@"java.allocated_memory", target);
        NSLog(@"[VerseEngine] RAM allocation %ld MB (physical %ld MB)", (long)target, (long)physicalMB);
    }

    [self updateProfileForVersion:versionId];

    // 版本级渲染器覆盖：设置页为单个版本指定渲染器后，启动该版本时生效
    NSString *rendererOverride = [NSUserDefaults.standardUserDefaults
        stringForKey:[NSString stringWithFormat:@"verse.versionRenderer.%@", versionId]];
    if (rendererOverride.length > 0) {
        setPrefObject(@"video.renderer", rendererOverride);
        NSLog(@"[VerseEngine] Renderer override for %@: %@", versionId, rendererOverride);
    }

    if (remoteVersionList.count > 2) {
        [self startDownload:versionId];
        return;
    }

    [self postState:@"preparing" message:@"正在获取版本清单" progress:0];
    AFHTTPSessionManager *manager = [AFHTTPSessionManager manager];
    [manager GET:@"https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
      parameters:nil
         headers:nil
        progress:nil
         success:^(NSURLSessionTask *task, NSDictionary *responseObject) {
        remoteVersionList = [@[
            @{@"id": @"latest-release", @"type": @"release"},
            @{@"id": @"latest-snapshot", @"type": @"snapshot"}
        ] mutableCopy];
        [remoteVersionList addObjectsFromArray:responseObject[@"versions"]];
        setPrefObject(@"internal.latest_version", responseObject[@"latest"]);
        [self startDownload:versionId];
    } failure:^(NSURLSessionTask *task, NSError *error) {
        [self postState:@"error" message:error.localizedDescription progress:0];
        showDialog(localize(@"Error", nil), error.localizedDescription);
    }];
}

/// 把当前 profile 指向目标版本；gameDir 用 "." 表示实例根目录，保持与 Android 版本隔离语义一致
- (void)updateProfileForVersion:(NSString *)versionId {
    [PLProfiles updateCurrent];
    PLProfiles *profiles = PLProfiles.current;
    NSMutableDictionary *allProfiles = profiles.profiles;
    if (![allProfiles isKindOfClass:NSMutableDictionary.class]) {
        profiles.profileDict[@"profiles"] = [NSMutableDictionary dictionary];
        allProfiles = profiles.profileDict[@"profiles"];
    }

    NSString *name = @"(Default)";
    NSMutableDictionary *profile = allProfiles[name];
    if (![profile isKindOfClass:NSMutableDictionary.class]) {
        profile = [@{@"name": name} mutableCopy];
        allProfiles[name] = profile;
    }
    profile[@"lastVersionId"] = versionId;
    profile[@"gameDir"] = @".";
    profiles.profileDict[@"selectedProfile"] = name;
    [profiles save];
    [PLProfiles updateCurrent];
}

- (void)startDownload:(NSString *)versionId {
    self.task = [MinecraftResourceDownloadTask new];
    __weak typeof(self) weakSelf = self;
    self.task.handleError = ^{
        if (weakSelf.observingProgress) {
            [weakSelf.task.progress removeObserver:weakSelf forKeyPath:@"fractionCompleted"];
            weakSelf.observingProgress = NO;
        }
        [weakSelf postState:@"error" message:nil progress:0];
        weakSelf.task = nil;
    };

    dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT, 0), ^{
        [weakSelf.task downloadVersion:@{@"id": versionId, @"type": @"custom"}];
        dispatch_async(dispatch_get_main_queue(), ^{
            if (weakSelf.task.progress == nil) {
                [weakSelf postState:@"error" message:@"下载任务未启动" progress:0];
                return;
            }
            weakSelf.observingProgress = YES;
            [weakSelf.task.progress addObserver:weakSelf
                                     forKeyPath:@"fractionCompleted"
                                        options:NSKeyValueObservingOptionInitial
                                        context:nil];
            [weakSelf postState:@"downloading" message:nil progress:0];
        });
    });
}

- (void)observeValueForKeyPath:(NSString *)keyPath
                      ofObject:(id)object
                        change:(NSDictionary<NSKeyValueChangeKey, id> *)change
                       context:(void *)context {
    if (![keyPath isEqualToString:@"fractionCompleted"] || !self.observingProgress ||
        object != self.task.progress) {
        [super observeValueForKeyPath:keyPath ofObject:object change:change context:context];
        return;
    }

    MinecraftResourceDownloadTask *task = self.task;
    NSProgress *progress = task.progress;
    [self postState:@"downloading" message:progress.localizedAdditionalDescription progress:progress.fractionCompleted];

    if (!progress.finished) {
        return;
    }

    [progress removeObserver:self forKeyPath:@"fractionCompleted"];
    self.observingProgress = NO;
    NSDictionary *metadata = task.metadata;
    NSString *versionId = self.pendingVersionId;
    BOOL shouldLaunch = self.launchAfterInstall;
    // 先置空，KVO 回调可能来自后台线程且可能重复触发，保证收尾只执行一次
    self.task = nil;

    dispatch_async(dispatch_get_main_queue(), ^{
        if (metadata == nil) {
            [self postState:@"error" message:@"安装完成后未取到版本元数据" progress:0];
            return;
        }

        if (!shouldLaunch) {
            [self postState:@"installed"
                    message:@"安装完成"
                   progress:1
                      extra:@{@"versionId": versionId ?: @""}];
            return;
        }

        [self postState:@"launching" message:@"正在启动游戏" progress:1];
        [self launchWithMetadata:metadata];
    });
}

- (void)launchWithMetadata:(NSDictionary *)metadata {
    // 1.16 及更早（含旧版/Alpha/Beta）没有 LWJGL3 的 ANGLE 路径，必须走 gl4es
    NSString *versionId = metadata[@"id"];
    NSString *renderer = verseRendererForVersion(versionId);
    setPrefObject(@"video.renderer", renderer);
    NSLog(@"[VerseEngine] renderer for %@ => %@", versionId, renderer);

    if (isJITEnabled(false)) {
        [self presentSurfaceWithMetadata:metadata];
        return;
    }

    // iOS 17.4+：通过 StikDebug 的 URL Scheme 请求附加调试器以开启 JIT
    NSURL *jitURL = nil;
    if (@available(iOS 17.4, *)) {
        NSString *urlString = [NSString stringWithFormat:@"stikjit://enable-jit?bundle-id=%@&pid=%d",
                               NSBundle.mainBundle.bundleIdentifier, getpid()];
        jitURL = [NSURL URLWithString:urlString];
    } else if (@available(iOS 16.7, *)) {
        jitURL = [NSURL URLWithString:[NSString stringWithFormat:@"sidestore://sidejit-enable?pid=%d", getpid()]];
    }

    if (jitURL == nil || ![UIApplication.sharedApplication canOpenURL:jitURL]) {
        [self postState:@"error" message:@"未安装 JIT 工具" progress:0];
        showDialog(localize(@"Error", nil),
                   @"未检测到 JIT。请先安装 StikDebug（或 SideStore），为 Verse 开启 JIT 后再启动游戏。");
        return;
    }
    [UIApplication.sharedApplication openURL:jitURL options:@{} completionHandler:nil];

    [self postState:@"waiting_jit" message:@"等待 JIT 启用" progress:1];
    __weak typeof(self) weakSelf = self;
    dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT, 0), ^{
        // 最多等待 180 秒，避免 StikDebug 未安装时无限等待
        int waited = 0;
        while (!isJITEnabled(false) && waited < 1800) {
            usleep(100 * 1000);
            waited++;
        }
        BOOL ready = isJITEnabled(false);
        dispatch_async(dispatch_get_main_queue(), ^{
            if (ready) {
                [weakSelf presentSurfaceWithMetadata:metadata];
            } else {
                [weakSelf postState:@"error" message:@"未检测到 JIT，请先用 StikDebug/SideStore 开启 JIT 后再启动" progress:0];
                showDialog(localize(@"Error", nil),
                           @"未检测到 JIT。请先用 StikDebug / SideStore 为 Verse 开启 JIT 后再启动游戏。");
            }
        });
    });
}

- (void)presentSurfaceWithMetadata:(NSDictionary *)metadata {
    UIWindow *window = mainWindow ?: UIApplication.sharedApplication.windows.firstObject;
    if (window == nil) {
        [self postState:@"error" message:@"未找到可用窗口" progress:0];
        return;
    }
    [self postState:@"launching" message:@"正在启动游戏" progress:1];
    UIKit_launchMinecraftSurfaceVC(window, metadata);
}

@end
