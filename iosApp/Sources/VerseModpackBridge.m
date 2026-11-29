#import <Foundation/Foundation.h>

#import "MinecraftResourceDownloadTask.h"
#import "PLProfiles.h"
#import "installer/modpack/ModrinthAPI.h"
#import "utils.h"

static NSString *const kVerseHostRequest = @"VerseHostRequest";
static NSString *const kVerseHostEvent = @"VerseHostEvent";
static NSString *const kModpackStateKey = @"verse.modpack.state";

static void *VerseModpackProgressContext = &VerseModpackProgressContext;

static void verse_modpack_post_event(NSString *action) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [NSNotificationCenter.defaultCenter postNotificationName:kVerseHostEvent
                                                          object:nil
                                                        userInfo:@{@"action": action}];
    });
}

/// 写入状态：phase \t progress \t title \t iconUrl \t status \t error \t profile
static void verse_modpack_write_state(NSString *phase,
                                      float progress,
                                      NSString *title,
                                      NSString *iconUrl,
                                      NSString *status,
                                      NSString *error,
                                      NSString *profile) {
    NSMutableArray<NSString *> *fields = [@[
        phase ?: @"idle",
        [NSString stringWithFormat:@"%.4f", progress],
        title ?: @"",
        iconUrl ?: @"",
        status ?: @"",
        error ?: @"",
        profile ?: @""
    ] mutableCopy];
    for (NSUInteger i = 0; i < fields.count; i++) {
        fields[i] = [fields[i] stringByReplacingOccurrencesOfString:@"\t" withString:@" "];
        fields[i] = [fields[i] stringByReplacingOccurrencesOfString:@"\n" withString:@" "];
    }
    [NSUserDefaults.standardUserDefaults setObject:[fields componentsJoinedByString:@"\t"]
                                           forKey:kModpackStateKey];
}

/**
 * 整合包安装桥：复用紫水晶自带的 mrpack 安装链路
 * （MinecraftResourceDownloadTask + ModrinthAPI），下载 mods/材质/配置、
 * 解压 overrides、下载 Fabric/Quilt loader JSON 并创建 profile。
 * 进度通过 KVO 写入 NSUserDefaults，共享 UI 轮询展示下载弹窗。
 */
@interface VerseModpackBridge : NSObject

@property(nonatomic) MinecraftResourceDownloadTask *task;
@property(nonatomic) NSString *title;
@property(nonatomic) NSString *iconUrl;
@property(nonatomic) BOOL observing;

+ (instancetype)shared;
@end

@implementation VerseModpackBridge

+ (instancetype)shared {
    static VerseModpackBridge *bridge;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        bridge = [VerseModpackBridge new];
    });
    return bridge;
}

+ (void)load {
    [NSNotificationCenter.defaultCenter addObserver:[self shared]
                                           selector:@selector(handleRequest:)
                                               name:kVerseHostRequest
                                             object:nil];
}

- (void)handleRequest:(NSNotification *)notification {
    NSString *action = notification.userInfo[@"action"];
    if (![action isKindOfClass:NSString.class]) {
        return;
    }
    if ([action isEqualToString:@"modpack.install"]) {
        NSDictionary *info = notification.userInfo;
        NSString *fileUrl = info[@"fileUrl"];
        if (fileUrl.length == 0) {
            verse_modpack_write_state(@"error", -1, info[@"title"], info[@"iconUrl"],
                                      @"", @"整合包下载地址为空", @"");
            verse_modpack_post_event(@"modpack.changed");
            return;
        }
        [self installWithTitle:info[@"title"] ?: @"整合包"
                        iconUrl:info[@"iconUrl"]
                         fileUrl:fileUrl
                        fileSize:[info[@"fileSize"] unsignedLongLongValue]];
    } else if ([action isEqualToString:@"modpack.dismiss"]) {
        verse_modpack_write_state(@"idle", -1, @"", @"", @"", @"", @"");
        verse_modpack_post_event(@"modpack.changed");
    }
}

- (void)installWithTitle:(NSString *)title
                 iconUrl:(NSString *)iconUrl
                  fileUrl:(NSString *)fileUrl
                 fileSize:(unsigned long long)fileSize {
    if (self.task != nil) {
        verse_modpack_write_state(@"error", -1, title, iconUrl, @"", @"已有整合包正在安装", @"");
        verse_modpack_post_event(@"modpack.changed");
        return;
    }
    self.title = title;
    self.iconUrl = iconUrl;
    verse_modpack_write_state(@"download", -1, title, iconUrl, @"准备下载整合包", @"", @"");
    verse_modpack_post_event(@"modpack.changed");

    NSMutableDictionary *detail = [@{
        @"id": @"verse-modpack",
        @"title": title,
        @"imageUrl": iconUrl ?: @"",
        @"versionNames": @[title],
        @"mcVersionNames": @[@""],
        @"versionSizes": @[@(fileSize)],
        @"versionUrls": @[fileUrl],
        @"versionHashes": @[NSNull.null],
        @"versionDetailsLoaded": @YES
    } mutableCopy];

    self.task = [MinecraftResourceDownloadTask new];
    __weak typeof(self) weakSelf = self;
    self.task.handleError = ^{
        [weakSelf stopObserving];
        verse_modpack_write_state(@"error", -1, weakSelf.title, weakSelf.iconUrl,
                                  @"", @"整合包下载失败，请检查网络后重试", @"");
        verse_modpack_post_event(@"modpack.changed");
        weakSelf.task = nil;
    };

    dispatch_async(dispatch_get_global_queue(QOS_CLASS_USER_INITIATED, 0), ^{
        // 项目图标：引擎会从临时目录读取 icon.png 作为新版本图标
        if (iconUrl.length > 0) {
            NSData *iconData = [NSData dataWithContentsOfURL:[NSURL URLWithString:iconUrl]];
            if (iconData.length > 0) {
                NSString *iconPath = [NSTemporaryDirectory() stringByAppendingPathComponent:@"icon.png"];
                [iconData writeToFile:iconPath atomically:YES];
            }
        }
        ModrinthAPI *api = [ModrinthAPI new];
        [weakSelf.task downloadModpackFromAPI:api detail:detail atIndex:0];
        dispatch_async(dispatch_get_main_queue(), ^{
            if (weakSelf.task.progress == nil) {
                verse_modpack_write_state(@"error", -1, weakSelf.title, weakSelf.iconUrl,
                                          @"", @"整合包任务未启动", @"");
                verse_modpack_post_event(@"modpack.changed");
                return;
            }
            weakSelf.observing = YES;
            [weakSelf.task.progress addObserver:weakSelf
                                     forKeyPath:@"fractionCompleted"
                                        options:NSKeyValueObservingOptionInitial
                                        context:VerseModpackProgressContext];
        });
    });
}

- (void)observeValueForKeyPath:(NSString *)keyPath
                      ofObject:(id)object
                        change:(NSDictionary<NSKeyValueChangeKey, id> *)change
                       context:(void *)context {
    if (context != VerseModpackProgressContext ||
        ![keyPath isEqualToString:@"fractionCompleted"] ||
        !self.observing || object != self.task.progress) {
        [super observeValueForKeyPath:keyPath ofObject:object change:change context:context];
        return;
    }
    MinecraftResourceDownloadTask *task = self.task;
    NSProgress *progress = task.progress;
    float fraction = (float)progress.fractionCompleted;
    if (!progress.finished) {
        verse_modpack_write_state(@"download", fraction, self.title, self.iconUrl,
                                  progress.localizedAdditionalDescription ?: @"下载并安装整合包中",
                                  @"", @"");
        verse_modpack_post_event(@"modpack.changed");
        return;
    }

    [self stopObserving];
    self.task = nil;
    [PLProfiles updateCurrent];
    NSString *profileName = PLProfiles.current.selectedProfileName ?: @"";
    // 让共享层拿到最新 profile 列表
    [NSNotificationCenter.defaultCenter postNotificationName:kVerseHostRequest
                                                      object:nil
                                                    userInfo:@{@"action": @"profiles.list"}];
    verse_modpack_write_state(@"done", 1, self.title, self.iconUrl,
                              @"整合包安装完成，回到主页即可启动",
                              @"", profileName);
    verse_modpack_post_event(@"modpack.changed");
}

- (void)stopObserving {
    if (self.observing) {
        self.observing = NO;
        @try {
            [self.task.progress removeObserver:self forKeyPath:@"fractionCompleted"];
        } @catch (NSException *exception) {
            NSLog(@"[VerseModpack] removeObserver failed: %@", exception);
        }
    }
}

@end
