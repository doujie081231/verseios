#import <UIKit/UIKit.h>
#import <QuartzCore/QuartzCore.h>
#import <CommonCrypto/CommonDigest.h>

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
static NSString *const kVerseEngineLaunchProfileNotification = @"VerseEngineLaunchProfile";
static NSString *const kVerseEngineInstallNotification = @"VerseEngineInstall";
static NSString *const kVerseEngineCancelInstallNotification = @"VerseEngineCancelInstall";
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
/// 非空表示启动的是已保存 profile（整合包）：不覆盖 profile 的 gameDir/版本
@property(nonatomic, copy) NSString *pendingProfileName;
/// YES：下载完成后直接启动游戏；NO：只安装，安装完成后通知 Compose 更新当前版本
@property(nonatomic) BOOL launchAfterInstall;
/// 是否正在 KVO 观察进度，避免重复移除导致崩溃
@property(nonatomic) BOOL observingProgress;
/// 当前正在观察的进度对象（强引用，避免观察期间被提前释放）
@property(nonatomic, strong) NSProgress *observedProgress;
/// 下载速度采样：上一次的字节数与时间戳
@property(nonatomic) long long lastSampledUnits;
@property(nonatomic) NSTimeInterval lastSampleTime;
@property(nonatomic) double smoothedSpeed;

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
    [NSNotificationCenter.defaultCenter addObserver:[self sharedBridge]
                                           selector:@selector(handleLaunchProfileNotification:)
                                               name:kVerseEngineLaunchProfileNotification
                                             object:nil];
    [NSNotificationCenter.defaultCenter addObserver:[self sharedBridge]
                                           selector:@selector(handleCancelInstallNotification:)
                                               name:kVerseEngineCancelInstallNotification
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

- (void)handleCancelInstallNotification:(NSNotification *)notification {
    dispatch_async(dispatch_get_main_queue(), ^{
        NSLog(@"[VerseEngine] cancel install %@", self.pendingVersionId ?: @"-");
        [self.task cancelDownload];
        [self stopObservingProgress];
        self.task = nil;
        [self postState:@"error" message:@"已取消下载" progress:0];
    });
}

- (void)handleLaunchProfileNotification:(NSNotification *)notification {
    id target = notification.object;
    if (![target isKindOfClass:NSString.class] || [target length] == 0) {
        return;
    }
    dispatch_async(dispatch_get_main_queue(), ^{
        [self launchProfile:(NSString *)target];
    });
}

/// 启动已保存 profile（整合包）：选中该 profile 但不覆盖它的 gameDir / 版本
- (void)launchProfile:(NSString *)profileName {
    [PLProfiles updateCurrent];
    NSDictionary *profile = PLProfiles.current.profiles[profileName];
    if (![profile isKindOfClass:NSDictionary.class]) {
        [self postState:@"error" message:@"未找到该版本配置" progress:0];
        return;
    }
    NSString *versionId = profile[@"lastVersionId"];
    if (versionId.length == 0) {
        [self postState:@"error" message:@"版本配置缺少版本号" progress:0];
        return;
    }
    PLProfiles.current.selectedProfileName = profileName;
    [PLProfiles.current save];
    [PLProfiles updateCurrent];
    [self prepareVersion:versionId profileName:profileName launch:YES];
}

- (void)installVersion:(NSString *)versionId {
    [self prepareVersion:versionId profileName:nil launch:self.launchAfterInstall];
}

- (void)prepareVersion:(NSString *)versionId profileName:(NSString *)profileName launch:(BOOL)launch {
    NSLog(@"[VerseEngine] prepare version=%@ profile=%@ launch=%d cachedVersions=%lu",
          versionId, profileName ?: @"-", launch, (unsigned long)remoteVersionList.count);
    self.pendingVersionId = versionId;
    self.pendingProfileName = profileName;
    self.launchAfterInstall = launch;
    // 带上目标版本/profile：Compose 侧据此在「启动失败」时重试同一目标
    [self postState:@"preparing" message:nil progress:0
               extra:@{@"versionId": versionId ?: @"",
                       @"profile": profileName ?: @"",
                       @"launch": @(launch)}];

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

    // 普通版本：把 (Default) profile 指向该版本；整合包保留自己的 profile 与 gameDir
    if (profileName.length == 0) {
        [self updateProfileForVersion:versionId];
    }

    if (remoteVersionList.count > 2) {
        [self startDownload:versionId];
        return;
    }

    [self postState:@"preparing" message:@"正在获取版本清单" progress:0];
    AFHTTPSessionManager *manager = [AFHTTPSessionManager manager];
    // bmclapi 会 302 到自己的文件服务，响应头是 application/octet-stream；
    // AFJSONResponseSerializer 默认只认 application/json，会报
    // "Request failed: unacceptable content-type: application/octet-stream"，
    // 导致首屏取不出版本列表。这里把这两种也当作 JSON 解析。
    NSSet *extraTypes = [NSSet setWithArray:@[@"application/octet-stream", @"text/plain"]];
    manager.responseSerializer.acceptableContentTypes =
        [manager.responseSerializer.acceptableContentTypes setByAddingObjectsFromSet:extraTypes];
    // 版本清单按顺序回退：国内网络对 mojang 官方域名的 DNS 经常直接 NXDOMAIN，
    // 而 bmclapi 镜像偶尔也会整体不可用（日志里的「未能找到使用指定主机名的服务器」就是 DNS 失败）。
    NSArray<NSString *> *manifestUrls = @[
        @"https://bmclapi2.bangbang93.com/mc/game/version_manifest_v2.json",
        @"https://bmclapi.bangbang93.com/mc/game/version_manifest_v2.json",
        @"https://launchermeta.mojang.com/mc/game/version_manifest_v2.json",
        @"https://piston-meta.mojang.com/mc/game/version_manifest_v2.json",
    ];
    __block void (^tryManifest)(NSUInteger);
    __block NSString *lastError = nil;
    tryManifest = ^(NSUInteger index) {
        if (index >= manifestUrls.count) {
            NSLog(@"[VerseEngine] version manifest failed on all hosts: %@", lastError);
            [self postState:@"error" message:lastError ?: @"离线" progress:0];
            showDialog(localize(@"Error", nil), lastError ?: localize(@"Error", nil));
            return;
        }
        NSString *url = manifestUrls[index];
        NSLog(@"[VerseEngine] version manifest try[%lu] %@", (unsigned long)index, url);
        [manager GET:url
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
            NSLog(@"[VerseEngine] version manifest loaded: %lu (from %@)",
                  (unsigned long)remoteVersionList.count, url);
            [self startDownload:versionId];
        } failure:^(NSURLSessionTask *task, NSError *error) {
            NSLog(@"[VerseEngine] version manifest try[%lu] failed: %@ (%ld)",
                  (unsigned long)index, error.localizedDescription, (long)error.code);
            lastError = error.localizedDescription;
            tryManifest(index + 1);
        }];
    };
    tryManifest(0);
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

/// 该版本在清单里的原始下载地址与 sha1（清单 v2 两者都有）
- (NSString *)manifestField:(NSString *)field forVersion:(NSString *)versionId {
    for (NSDictionary *item in remoteVersionList) {
        if (![item isKindOfClass:NSDictionary.class]) continue;
        if (![item[@"id"] isEqual:versionId]) continue;
        id value = item[field];
        if ([value isKindOfClass:NSString.class]) return value;
    }
    return nil;
}

- (NSString *)sha1HexOf:(NSData *)data {
    unsigned char digest[CC_SHA1_DIGEST_LENGTH];
    CC_SHA1(data.bytes, (CC_LONG)data.length, digest);
    NSMutableString *hex = [NSMutableString stringWithCapacity:CC_SHA1_DIGEST_LENGTH * 2];
    for (int i = 0; i < CC_SHA1_DIGEST_LENGTH; i++) {
        [hex appendFormat:@"%02x", digest[i]];
    }
    return hex;
}

/// 同步取一个 URL 的原始字节（失败返回 nil）。只在后台线程调用。
- (NSData *)syncGet:(NSString *)url {
    AFHTTPSessionManager *manager = [AFHTTPSessionManager manager];
    manager.responseSerializer = [AFHTTPResponseSerializer serializer];
    manager.responseSerializer.acceptableContentTypes = nil;
    __block NSData *result = nil;
    dispatch_semaphore_t sema = dispatch_semaphore_create(0);
    [manager GET:url parameters:nil headers:nil progress:nil
         success:^(NSURLSessionTask *task, id responseObject) {
        if ([responseObject isKindOfClass:NSData.class]) {
            result = responseObject;
        }
        dispatch_semaphore_signal(sema);
    } failure:^(NSURLSessionTask *task, NSError *error) {
        dispatch_semaphore_signal(sema);
    }];
    dispatch_semaphore_wait(sema, dispatch_time(DISPATCH_TIME_NOW, (int64_t)(25 * NSEC_PER_SEC)));
    return result;
}

/// 版本 json 的兜底获取：手机侧 piston-meta 常常解析失败，bmclapi 的 /version/<id>/json
/// 又会 302 到已废弃的 mcsw.io。这里按「清单 URL → bmclapi 固定路径 → 官方 launchermeta」
/// 依次尝试，成功后直接落盘，MCDL 随后看到文件已存在就会跳过自己那次下载。
- (void)prefetchVersionJson:(NSString *)versionId {
    if (versionId.length == 0) return;
    NSString *gameDir = getenv("GAME_DIR") ? @(getenv("GAME_DIR")) : nil;
    if (gameDir.length == 0) return;
    NSString *dir = [gameDir stringByAppendingPathComponent:
                     [@"versions" stringByAppendingPathComponent:versionId]];
    NSString *path = [dir stringByAppendingPathComponent:
                      [versionId stringByAppendingString:@".json"]];
    NSString *expected = [self manifestField:@"sha1" forVersion:versionId];
    NSData *existing = [NSData dataWithContentsOfFile:path];
    if (existing.length > 0 &&
        (expected.length == 0 || [[self sha1HexOf:existing] isEqualToString:expected])) {
        return;
    }
    NSMutableArray<NSString *> *candidates = [NSMutableArray array];
    NSString *fromManifest = [self manifestField:@"url" forVersion:versionId];
    if (fromManifest.length > 0) [candidates addObject:fromManifest];
    [candidates addObject:[NSString stringWithFormat:
        @"https://bmclapi2.bangbang93.com/version/%@/json", versionId]];
    if (expected.length > 0) {
        [candidates addObject:[NSString stringWithFormat:
            @"https://launchermeta.mojang.com/v1/packages/%@/%@.json", expected, versionId]];
    }
    for (NSString *url in candidates) {
        NSData *data = [self syncGet:url];
        if (data.length == 0) {
            NSLog(@"[VerseEngine] version json: empty from %@", url);
            continue;
        }
        id json = [NSJSONSerialization JSONObjectWithData:data options:0 error:nil];
        if (![json isKindOfClass:NSDictionary.class]) {
            NSLog(@"[VerseEngine] version json: not json from %@", url);
            continue;
        }
        if (expected.length > 0 && ![[self sha1HexOf:data] isEqualToString:expected]) {
            NSLog(@"[VerseEngine] version json: sha1 mismatch from %@", url);
            continue;
        }
        [NSFileManager.defaultManager createDirectoryAtPath:dir
                                withIntermediateDirectories:YES
                                                 attributes:nil
                                                      error:nil];
        if ([data writeToFile:path atomically:YES]) {
            NSLog(@"[VerseEngine] version json prefetched from %@ (%lu B)",
                  url, (unsigned long)data.length);
            return;
        }
    }
    NSLog(@"[VerseEngine] version json prefetch failed for %@", versionId);
}

- (void)startDownload:(NSString *)versionId {    // 同一时间只保留一个下载任务，先安全清理上一次的 KVO 观察
    [self stopObservingProgress];
    self.task = nil;

    NSLog(@"[VerseEngine] start download %@", versionId);
    MinecraftResourceDownloadTask *task = [MinecraftResourceDownloadTask new];
    self.task = task;
    __weak typeof(self) weakSelf = self;
    __weak MinecraftResourceDownloadTask *weakTask = task;
    task.handleError = ^{
        dispatch_async(dispatch_get_main_queue(), ^{
            if (weakTask == nil || weakSelf.task != weakTask) {
                return;
            }
            NSLog(@"[VerseEngine] download error for %@", versionId);
            NSString *detail = getPrefObject(@"engine.lastError");
            [weakSelf stopObservingProgress];
            weakSelf.task = nil;
            [weakSelf postState:@"error"
                       message:(detail.length > 0 ? detail : @"下载失败，请检查网络后重试")
                      progress:0];
        });
    };

    dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT, 0), ^{
        // 先把版本 json 拿到手（手机侧 piston-meta 常解析失败），否则 MCDL 一定在第一步就报错
        [weakSelf prefetchVersionJson:versionId];
        [weakTask downloadVersion:@{@"id": versionId, @"type": @"custom"}];
        dispatch_async(dispatch_get_main_queue(), ^{
            if (weakTask == nil || weakSelf.task != weakTask) {
                return;
            }
            NSProgress *progress = weakTask.progress;
            if (progress == nil) {
                NSLog(@"[VerseEngine] download task did not start for %@", versionId);
                [weakSelf postState:@"error" message:@"下载任务未启动" progress:0];
                return;
            }
            NSLog(@"[VerseEngine] observing progress for %@ total=%lld",
                  versionId, (long long)progress.totalUnitCount);
            [weakSelf beginObservingProgress:progress task:weakTask];
        });
    });
}

/// 注册进度观察。注意不能使用 NSKeyValueObservingOptionInitial：
/// 该选项会在 addObserver 调用内部同步回调，此时观察者尚未完成注册，
/// 若在回调里 removeObserver 会抛 NSRangeException（真机已复现 SIGABRT 崩溃）。
- (void)beginObservingProgress:(NSProgress *)progress task:(MinecraftResourceDownloadTask *)task {
    if (progress == nil || task == nil || task != self.task) {
        return;
    }
    [self stopObservingProgress];
    self.observedProgress = progress;
    self.observingProgress = YES;
    self.lastSampledUnits = progress.completedUnitCount;
    self.lastSampleTime = CACurrentMediaTime();
    self.smoothedSpeed = 0;
    [progress addObserver:self forKeyPath:@"fractionCompleted" options:0 context:nil];

    if (progress.finished) {
        // 文件已全部就绪（无需下载），直接走收尾流程
        NSLog(@"[VerseEngine] progress already finished for %@", self.pendingVersionId);
        [self finishTaskIfCurrent:task];
        return;
    }
    [self postState:@"downloading"
           message:nil
          progress:progress.fractionCompleted
             extra:[self installExtraForProgress:progress]];
}

/// 下载弹窗所需的阶段 / 当前文件 / 字节数 / 实时速度
- (NSDictionary *)installExtraForProgress:(NSProgress *)progress {
    NSString *stage = getPrefObject(@"engine.installStage") ?: @"files";
    NSString *file = getPrefObject(@"engine.installFile") ?: @"";
    return @{
        @"stage": stage,
        @"file": file,
        @"downloaded": @(progress.completedUnitCount),
        @"total": @(progress.totalUnitCount),
        @"speed": @(self.smoothedSpeed)
    };
}

/// 移除进度观察，重复调用安全
- (void)stopObservingProgress {
    NSProgress *progress = self.observedProgress;
    BOOL observing = self.observingProgress;
    self.observedProgress = nil;
    self.observingProgress = NO;
    if (!observing || progress == nil) {
        return;
    }
    @try {
        [progress removeObserver:self forKeyPath:@"fractionCompleted"];
    } @catch (NSException *exception) {
        NSLog(@"[VerseEngine] removeObserver ignored: %@", exception.reason);
    }
}

- (void)observeValueForKeyPath:(NSString *)keyPath
                      ofObject:(id)object
                        change:(NSDictionary<NSKeyValueChangeKey, id> *)change
                       context:(void *)context {
    if (![keyPath isEqualToString:@"fractionCompleted"]) {
        [super observeValueForKeyPath:keyPath ofObject:object change:change context:context];
        return;
    }

    MinecraftResourceDownloadTask *task = self.task;
    if (task == nil || object != task.progress) {
        return;
    }
    NSProgress *progress = task.progress;
    // 速度采样：completedUnitCount 在本任务里就是“已下载字节数”
    long long units = progress.completedUnitCount;
    NSTimeInterval now = CACurrentMediaTime();
    if (self.lastSampleTime > 0 && now > self.lastSampleTime) {
        double instant = (units - self.lastSampledUnits) / (now - self.lastSampleTime);
        if (instant >= 0 && instant < 200.0 * 1024 * 1024) {
            self.smoothedSpeed = self.smoothedSpeed <= 0
                ? instant : (self.smoothedSpeed * 0.6 + instant * 0.4);
        }
    }
    self.lastSampledUnits = units;
    self.lastSampleTime = now;
    [self postState:@"downloading"
           message:progress.localizedAdditionalDescription
          progress:progress.fractionCompleted
             extra:[self installExtraForProgress:progress]];

    if (!progress.finished) {
        return;
    }
    // KVO 回调可能来自后台线程，收尾统一切回主线程，并校验任务仍是当前任务
    dispatch_async(dispatch_get_main_queue(), ^{
        [self finishTaskIfCurrent:task];
    });
}

/// 下载/安装收尾：只有当前任务生效，避免重复回调或旧任务覆盖新任务
- (void)finishTaskIfCurrent:(MinecraftResourceDownloadTask *)task {
    if (self.task != task) {
        return;
    }
    [self stopObservingProgress];
    // 先置空，KVO 回调可能重复触发，保证收尾只执行一次
    self.task = nil;

    NSDictionary *metadata = task.metadata;
    NSString *versionId = self.pendingVersionId;
    BOOL shouldLaunch = self.launchAfterInstall;
    // MCDL 在「SHA1 校验失败 → 重新下载」这条路径上不会回填 task.metadata，
    // 但版本 json 其实已经落盘（内容合法）。这里从磁盘读回来，
    // 避免明明装好了却报「安装完成后未取到版本元数据」。
    if (metadata == nil && versionId.length > 0) {
        NSString *jsonPath = [NSString stringWithFormat:@"%s/versions/%@/%@.json",
                              getenv("GAME_DIR"), versionId, versionId];
        NSData *jsonData = [NSData dataWithContentsOfFile:jsonPath];
        if (jsonData.length > 0) {
            id parsed = [NSJSONSerialization JSONObjectWithData:jsonData options:0 error:nil];
            if ([parsed isKindOfClass:NSDictionary.class]) {
                metadata = parsed;
                NSLog(@"[VerseEngine] metadata recovered from disk: %@", jsonPath);
            }
        }
    }
    NSLog(@"[VerseEngine] install finished %@ launch=%d metadata=%d",
          versionId, shouldLaunch, metadata != nil);

    if (metadata == nil) {
        [self postState:@"error" message:@"安装完成后未取到版本元数据" progress:0];
        return;
    }

    // 客户端 jar 是启动必需文件；缺失时不要假装安装成功，直接把真实原因抛给界面
    NSString *baseId = [metadata[@"id"] isKindOfClass:NSString.class] ? metadata[@"id"] : versionId;
    if (baseId.length > 0) {
        NSString *jarPath = [NSString stringWithFormat:@"%s/versions/%@/%@.jar",
                             getenv("GAME_DIR"), baseId, baseId];
        if (![NSFileManager.defaultManager fileExistsAtPath:jarPath]) {
            NSLog(@"[VerseEngine] install finished but client jar missing: %@", jarPath);
            [self postState:@"error"
                   message:@"客户端 jar 未下载完成，请检查网络后重试"
                  progress:0];
            return;
        }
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
}

- (void)launchWithMetadata:(NSDictionary *)metadata {
    // 1.16 及更早（含旧版/Alpha/Beta）没有 LWJGL3 的 ANGLE 路径，必须走 gl4es。
    // 优先级：版本级设置 > 全局设置（非 auto）> 按游戏版本自动选择。
    NSString *versionId = metadata[@"id"] ?: self.pendingVersionId;
    NSString *mcBaseId = metadata[@"inheritsFrom"] ?: versionId;
    NSString *renderer = nil;
    NSUserDefaults *defaults = NSUserDefaults.standardUserDefaults;
    NSArray<NSString *> *candidateIds = @[
        versionId ?: @"",
        mcBaseId ?: @"",
        self.pendingVersionId ?: @""
    ];
    for (NSString *candidate in candidateIds) {
        if (candidate.length == 0) {
            continue;
        }
        NSString *value = [defaults stringForKey:
            [NSString stringWithFormat:@"verse.versionRenderer.%@", candidate]];
        if (value.length > 0) {
            renderer = value;
            break;
        }
    }
    if (renderer.length == 0) {
        NSString *configured = getPrefObject(@"video.renderer");
        if (configured.length > 0 && ![configured isEqualToString:@"auto"]) {
            renderer = configured;
        }
    }
    if (renderer.length == 0) {
        renderer = verseRendererForVersion(mcBaseId);
    }
    setPrefObject(@"video.renderer", renderer);
    NSLog(@"[VerseEngine] renderer for %@ (base %@) => %@", versionId, mcBaseId, renderer);

    // 整合包实例目录：确保自定 gameDir 存在，避免 Java 侧首次写入失败
    if (self.pendingProfileName.length > 0) {
        NSString *profileGameDir = [PLProfiles resolveKeyForCurrentProfile:@"gameDir"];
        if (profileGameDir.length > 0) {
            NSString *path = [NSString stringWithFormat:@"%s/instances/%@/%@",
                getenv("AME_HOME"),
                getPrefObject(@"general.game_directory"),
                profileGameDir].stringByStandardizingPath;
            [NSFileManager.defaultManager createDirectoryAtPath:path
                                    withIntermediateDirectories:YES
                                                     attributes:nil
                                                          error:nil];
        }
    }

    // 无 JIT 解释模式：设置里显式开启时不等待调试器，直接用 -Xint 启动（AmethystZero 同款思路）
    BOOL noJitMode = [NSUserDefaults.standardUserDefaults boolForKey:@"verse.noJit"];
    if (isJITEnabled(false) || noJitMode) {
        if (noJitMode && !isJITEnabled(false)) {
            NSLog(@"[VerseEngine] launching in no-JIT interpreter mode");
            [self postState:@"launching" message:@"无 JIT 模式（解释执行，可能较慢）" progress:1];
        }
        [self presentSurfaceWithMetadata:metadata];
        return;
    }

    // iOS 17.4+：通过 StikDebug 的 URL Scheme 请求附加调试器以开启 JIT。
    // iOS 26+ 在需要 TXM/镜像内存的设备上必须同时携带 Universal JIT 脚本，
    // 否则 StikDebug 附加后 JVM 仍拿不到可执行内存（与 Amethyst 原生启动链一致）。
    NSURL *jitURL = nil;
    if (@available(iOS 17.4, *)) {
        NSString *scriptDataString = @"";
        if (DeviceHasJITFlags(JIT_FLAG_FORCE_MIRRORED | JIT_FLAG_HAS_TXM)) {
            NSData *scriptData = [NSData dataWithContentsOfFile:
                [NSBundle.mainBundle pathForResource:@"UniversalJIT26" ofType:@"js"]];
            if (scriptData.length > 0) {
                scriptDataString = [@"&script-data=" stringByAppendingString:
                    [scriptData base64EncodedStringWithOptions:0]];
                NSLog(@"[VerseEngine] JIT script attached, %lu bytes",
                      (unsigned long)scriptData.length);
            } else {
                NSLog(@"[VerseEngine] UniversalJIT26.js missing from bundle");
            }
        }
        NSString *urlString = [NSString stringWithFormat:@"stikjit://enable-jit?bundle-id=%@&pid=%d%@",
                               NSBundle.mainBundle.bundleIdentifier, getpid(), scriptDataString];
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
