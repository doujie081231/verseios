#import <UIKit/UIKit.h>
#import <AuthenticationServices/AuthenticationServices.h>
#import <UniformTypeIdentifiers/UniformTypeIdentifiers.h>
#import <ifaddrs.h>
#import <arpa/inet.h>
#import <net/if.h>
#import <netinet/in.h>

#import "LauncherPreferences.h"
#import "PLProfiles.h"
#import "CustomControlsViewController.h"
#import "authenticator/BaseAuthenticator.h"
#import "utils.h"

// 定义在 Amethyst 的 UIKit+hook.m 中
extern __weak UIWindow *mainWindow;

static NSString *const kVerseHostRequest = @"VerseHostRequest";
static NSString *const kVerseHostEvent = @"VerseHostEvent";

/// 从共享 Compose 层到原生层的最小宿主桥：
/// 设置读写、账户管理、局域网信息、日志分享。
/// 请求通过 NSNotificationCenter 同步回填（Kotlin 侧传入 NSMutableDictionary 作为 userInfo），
/// 需要弹窗/网络等异步动作则通过 VerseHostEvent 回传结果。
@interface VerseHostBridge : NSObject <ASWebAuthenticationPresentationContextProviding, UIDocumentPickerDelegate>
@property(nonatomic) ASWebAuthenticationSession *authSession;
+ (instancetype)shared;
@end

@implementation VerseHostBridge

+ (instancetype)shared {
    static VerseHostBridge *bridge;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        bridge = [VerseHostBridge new];
    });
    return bridge;
}

+ (void)load {
    [NSNotificationCenter.defaultCenter addObserver:[self shared]
                                           selector:@selector(handleRequest:)
                                               name:kVerseHostRequest
                                             object:nil];
}

#pragma mark - 事件与工具

static void verse_post_event(NSDictionary *info) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [NSNotificationCenter.defaultCenter postNotificationName:kVerseHostEvent
                                                          object:nil
                                                        userInfo:info];
    });
}

- (UIViewController *)presentingController {
    UIViewController *root = mainWindow.rootViewController;
    while (root.presentedViewController != nil) {
        root = root.presentedViewController;
    }
    return root;
}

#pragma mark - 请求分发

- (void)handleRequest:(NSNotification *)notification {
    NSMutableDictionary *info = (NSMutableDictionary *)notification.userInfo;
    NSString *action = info[@"action"];
    if (![action isKindOfClass:NSString.class]) {
        return;
    }

    if ([action isEqualToString:@"settings.load"]) {
        [self handleSettingsLoad];
    } else if ([action isEqualToString:@"settings.save"]) {
        [self handleSettingsSave:info];
    } else if ([action isEqualToString:@"settings.java"]) {
        [self handleJavaRuntimes];
    } else if ([action isEqualToString:@"controls.list"]) {
        [self handleControlLayouts];
    } else if ([action isEqualToString:@"controls.select"]) {
        [self handleSelectControlLayout:info];
    } else if ([action isEqualToString:@"accounts.list"]) {
        [self handleAccountsList];
    } else if ([action isEqualToString:@"accounts.createOffline"]) {
        [self handleCreateOffline:info];
    } else if ([action isEqualToString:@"accounts.select"]) {
        [self handleSelectAccount:info];
    } else if ([action isEqualToString:@"accounts.delete"]) {
        [self handleDeleteAccount:info];
    } else if ([action isEqualToString:@"profiles.list"]) {
        [self handleProfilesList];
    } else if ([action isEqualToString:@"feedback.pickMedia"]) {
        dispatch_async(dispatch_get_main_queue(), ^{
            [self handlePickMedia];
        });
    } else if ([action isEqualToString:@"accounts.microsoft"]) {
        dispatch_async(dispatch_get_main_queue(), ^{
            [self handleMicrosoftLogin];
        });
    } else if ([action isEqualToString:@"lan.info"]) {
        [self handleLanInfo];
    } else if ([action isEqualToString:@"lan.multiplayer.set"]) {
        [NSUserDefaults.standardUserDefaults setBool:[info[@"enabled"] boolValue]
                                              forKey:@"verse.multiplayerEnabled"];
    } else if ([action isEqualToString:@"lan.shareLog"]) {
        dispatch_async(dispatch_get_main_queue(), ^{
            [self shareLatestLog];
        });
    } else if ([action isEqualToString:@"ui.customControls"]) {
        dispatch_async(dispatch_get_main_queue(), ^{
            [self presentCustomControls];
        });
    }
}

/// 复用紫水晶自带的布局编辑器：拖动、缩放、保存都走引擎原有实现
- (void)presentCustomControls {
    CustomControlsViewController *controller = [[CustomControlsViewController alloc] init];
    controller.modalPresentationStyle = UIModalPresentationOverFullScreen;
    controller.getDefaultCtrl = ^NSString *() {
        return getPrefObject(@"control.default_ctrl");
    };
    controller.setDefaultCtrl = ^(NSString *name) {
        setPrefObject(@"control.default_ctrl", name);
    };
    [[self presentingController] presentViewController:controller animated:YES completion:nil];
}

#pragma mark - 设置

- (void)handleSettingsLoad {
    NSUserDefaults *defaults = NSUserDefaults.standardUserDefaults;
    [defaults setInteger:getPrefInt(@"java.allocated_memory") forKey:@"verse.settings.memoryMb"];
    [defaults setInteger:getPrefInt(@"video.resolution") forKey:@"verse.settings.resolutionPercent"];
    [defaults setObject:(getPrefObject(@"video.renderer") ?: @"auto") forKey:@"verse.settings.renderer"];
    [defaults setBool:getPrefBool(@"video.max_framerate") forKey:@"verse.settings.maxFramerate"];
    [defaults setBool:getPrefBool(@"video.performance_hud") forKey:@"verse.settings.performanceHud"];
    [defaults setBool:getPrefBool(@"general.debug_logging") forKey:@"verse.settings.debugLogging"];
    [defaults setBool:getPrefBool(@"control.gesture_mouse") forKey:@"verse.settings.gestureMouse"];
    [defaults setBool:getPrefBool(@"control.gyroscope_enable") forKey:@"verse.settings.gyroscope"];
}

- (void)handleSettingsSave:(NSDictionary *)info {
    if (info[@"memoryMb"] != nil) {
        setPrefInt(@"java.allocated_memory", [info[@"memoryMb"] integerValue]);
    }
    if (info[@"resolutionPercent"] != nil) {
        setPrefInt(@"video.resolution", [info[@"resolutionPercent"] integerValue]);
    }
    if (info[@"renderer"] != nil) {
        setPrefObject(@"video.renderer", info[@"renderer"]);
    }
    if (info[@"maxFramerate"] != nil) {
        setPrefBool(@"video.max_framerate", [info[@"maxFramerate"] boolValue]);
    }
    if (info[@"performanceHud"] != nil) {
        setPrefBool(@"video.performance_hud", [info[@"performanceHud"] boolValue]);
    }
    if (info[@"debugLogging"] != nil) {
        setPrefBool(@"general.debug_logging", [info[@"debugLogging"] boolValue]);
    }
    if (info[@"gestureMouse"] != nil) {
        setPrefBool(@"control.gesture_mouse", [info[@"gestureMouse"] boolValue]);
    }
    if (info[@"gyroscope"] != nil) {
        setPrefBool(@"control.gyroscope_enable", [info[@"gyroscope"] boolValue]);
    }
}

- (void)handleJavaRuntimes {
    NSDictionary *homes = getPrefObject(@"java.java_homes");
    NSMutableArray *versions = [NSMutableArray array];
    for (NSString *key in homes.allKeys) {
        if (key.integerValue > 0) {
            [versions addObject:key];
        }
    }
    [versions sortUsingComparator:^NSComparisonResult(NSString *a, NSString *b) {
        return [a integerValue] < [b integerValue] ? NSOrderedAscending : NSOrderedDescending;
    }];
    [NSUserDefaults.standardUserDefaults setObject:[versions componentsJoinedByString:@","]
                                           forKey:@"verse.java.list"];
}

- (void)handleControlLayouts {
    NSString *dir = [NSString stringWithFormat:@"%s/controlmap", getenv("AME_HOME")];
    NSArray *files = [NSFileManager.defaultManager contentsOfDirectoryAtPath:dir error:nil];
    NSMutableArray *lines = [NSMutableArray array];
    for (NSString *file in files) {
        if (![file.pathExtension isEqualToString:@"json"]) {
            continue;
        }
        [lines addObject:[NSString stringWithFormat:@"%@\t%@",
                          file, file.stringByDeletingPathExtension]];
    }
    [lines sortUsingSelector:@selector(caseInsensitiveCompare:)];
    NSUserDefaults *defaults = NSUserDefaults.standardUserDefaults;
    [defaults setObject:[lines componentsJoinedByString:@"\n"] forKey:@"verse.controls.list"];
    [defaults setObject:(getPrefObject(@"control.default_ctrl") ?: @"default.json")
                 forKey:@"verse.controls.current"];
}

- (void)handleSelectControlLayout:(NSDictionary *)info {
    NSString *file = info[@"file"];
    if ([file isKindOfClass:NSString.class] && file.length > 0) {
        setPrefObject(@"control.default_ctrl", file);
    }
}

#pragma mark - 账户

- (NSString *)accountsDir {
    return [NSString stringWithFormat:@"%s/accounts", getenv("AME_HOME")];
}

- (NSArray *)accountFiles {
    NSFileManager *fm = NSFileManager.defaultManager;
    NSString *dir = [self accountsDir];
    [fm createDirectoryAtPath:dir withIntermediateDirectories:YES attributes:nil error:nil];
    NSArray *files = [fm contentsOfDirectoryAtPath:dir error:nil];
    NSMutableArray *jsonFiles = [NSMutableArray array];
    for (NSString *file in files) {
        if ([file hasSuffix:@".json"]) {
            [jsonFiles addObject:file];
        }
    }
    return jsonFiles;
}

- (void)handleAccountsList {
    NSString *selected = getPrefObject(@"internal.selected_account");
    NSMutableArray *lines = [NSMutableArray array];
    for (NSString *file in [self accountFiles]) {
        NSString *path = [[self accountsDir] stringByAppendingPathComponent:file];
        NSDictionary *data = parseJSONFromFile(path);
        NSString *username = data[@"username"];
        if (username.length == 0) {
            continue;
        }
        NSString *type = data[@"xboxGamertag"] != nil ? @"microsoft" : @"offline";
        NSString *detail = data[@"xboxGamertag"] ?: @"离线账户";
        if ([username hasPrefix:@"Demo."]) {
            detail = @"演示账户";
        }
        BOOL isSelected = [username isEqualToString:selected];
        // 第 6 列：账户 UUID（正版账户用于加载皮肤头像/预览，离线账户为空）
        NSString *uuid = data[@"uuid"] ?: data[@"profileId"] ?: @"";
        [lines addObject:[NSString stringWithFormat:@"%@\t%@\t%@\t%@\t%d\t%@",
                          file, username, type, detail, isSelected ? 1 : 0,
                          [uuid isKindOfClass:NSString.class] ? uuid : @""]];
    }
    [NSUserDefaults.standardUserDefaults setObject:[lines componentsJoinedByString:@"\n"]
                                           forKey:@"verse.accounts.list"];
}

- (void)handleCreateOffline:(NSMutableDictionary *)info {
    NSString *raw = [info[@"username"] isKindOfClass:NSString.class] ? info[@"username"] : nil;
    NSString *name = [raw stringByTrimmingCharactersInSet:NSCharacterSet.whitespaceAndNewlineCharacterSet];
    NSLog(@"[VerseAccounts] createOffline name=%@", name ?: @"<nil>");
    // 与 Android 一致：字母/数字/下划线，1-16 位
    NSCharacterSet *allowed = [NSCharacterSet characterSetWithCharactersInString:
                               @"abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_"];
    BOOL invalid = name.length == 0 || name.length > 16 ||
        [name rangeOfCharacterFromSet:allowed.invertedSet].location != NSNotFound;
    if (invalid) {
        verse_post_event(@{
            @"action": @"accounts.changed",
            @"success": @NO,
            @"message": @"用户名只能包含字母、数字、下划线，长度 1-16"
        });
        return;
    }
    // 直接写标准离线账户文件，避免依赖 LocalAuthenticator 的内部状态
    NSString *dir = [self accountsDir];
    [[NSFileManager defaultManager] createDirectoryAtPath:dir
                              withIntermediateDirectories:YES
                                               attributes:nil
                                                    error:nil];
    NSString *path = [dir stringByAppendingPathComponent:[name stringByAppendingString:@".json"]];
    NSDictionary *data = @{
        @"username": name,
        @"profileId": @"00000000-0000-0000-0000-000000000000"
    };
    NSError *error = saveJSONToFile(data, path);
    NSLog(@"[VerseAccounts] createOffline write %@ error=%@", path, error);
    if (error == nil) {
        setPrefObject(@"internal.selected_account", name);
    }
    verse_post_event(@{
        @"action": @"accounts.changed",
        @"success": @(error == nil),
        @"message": error ? error.localizedDescription : @""
    });
}

- (void)handleSelectAccount:(NSMutableDictionary *)info {
    NSString *name = info[@"username"];
    if (![name isKindOfClass:NSString.class] || name.length == 0) {
        return;
    }
    id auth = [BaseAuthenticator loadSavedName:name];
    if (auth == nil) {
        verse_post_event(@{
            @"action": @"accounts.changed",
            @"success": @NO,
            @"message": @"账户文件不存在"
        });
        return;
    }
    [auth refreshTokenWithCallback:^(id status, BOOL success) {
        if (success) {
            setPrefObject(@"internal.selected_account", name);
        }
        verse_post_event(@{
            @"action": @"accounts.changed",
            @"success": @(success),
            @"message": success ? @"" : (status ? [status description] : @"登录失效，请重新登录")
        });
    }];
}

- (void)handleDeleteAccount:(NSMutableDictionary *)info {
    NSString *name = info[@"username"];
    if (![name isKindOfClass:NSString.class] || name.length == 0) {
        return;
    }
    NSString *path = [NSString stringWithFormat:@"%s/accounts/%@.json", getenv("AME_HOME"), name];
    [NSFileManager.defaultManager removeItemAtPath:path error:nil];
    NSString *selected = getPrefObject(@"internal.selected_account");
    if ([selected isEqualToString:name]) {
        setPrefObject(@"internal.selected_account", nil);
    }
    verse_post_event(@{@"action": @"accounts.changed", @"success": @YES, @"message": @""});
}

- (void)handleMicrosoftLogin {
    NSURL *url = [NSURL URLWithString:@"https://login.live.com/oauth20_authorize.srf?client_id=00000000402b5328&response_type=code&scope=service%3A%3Auser.auth.xboxlive.com%3A%3AMBI_SSL&redirect_url=https%3A%2F%2Flogin.live.com%2Foauth20_desktop.srf"];
    __weak typeof(self) weakSelf = self;
    self.authSession =
        [[ASWebAuthenticationSession alloc] initWithURL:url
        callbackURLScheme:@"ms-xal-00000000402b5328"
        completionHandler:^(NSURL * _Nullable callbackURL, NSError * _Nullable error)
    {
        typeof(self) strongSelf = weakSelf;
        strongSelf.authSession = nil;
        if (callbackURL == nil) {
            if (error.code != ASWebAuthenticationSessionErrorCodeCanceledLogin) {
                verse_post_event(@{
                    @"action": @"accounts.changed",
                    @"success": @NO,
                    @"message": error.localizedDescription ?: @"登录已取消"
                });
            }
            return;
        }
        NSMutableDictionary *queryItems = [NSMutableDictionary dictionary];
        for (NSURLQueryItem *item in [NSURLComponents componentsWithString:callbackURL.absoluteString].queryItems) {
            if (item.name.length > 0) {
                queryItems[item.name] = item.value ?: @"";
            }
        }
        NSString *authCode = queryItems[@"code"];
        if (authCode.length == 0) {
            NSString *message = queryItems[@"error_description"] ?: @"未获取到授权码";
            verse_post_event(@{
                @"action": @"accounts.changed",
                @"success": @NO,
                @"message": message
            });
            return;
        }
        [[[MicrosoftAuthenticator alloc] initWithInput:authCode] loginWithCallback:^(id status, BOOL success) {
            NSString *username = nil;
            if ([status isKindOfClass:NSString.class] && success) {
                username = status;
            } else if (status == nil && success && BaseAuthenticator.current.authData[@"username"] != nil) {
                username = BaseAuthenticator.current.authData[@"username"];
            }
            if (success && username.length > 0) {
                setPrefObject(@"internal.selected_account", username);
            }
            verse_post_event(@{
                @"action": @"accounts.changed",
                @"success": @(success),
                @"message": success ? @"" : (status ? [status description] : @"登录失败")
            });
        }];
    }];
    self.authSession.prefersEphemeralWebBrowserSession = YES;
    self.authSession.presentationContextProvider = self;
    if (![self.authSession start]) {
        verse_post_event(@{
            @"action": @"accounts.changed",
            @"success": @NO,
            @"message": @"无法打开登录页面"
        });
    }
}

#pragma mark - 存储 / 配置

/// 已保存的 profile（含整合包）：name \t lastVersionId \t isModpack
- (void)handleProfilesList {
    [PLProfiles updateCurrent];
    NSMutableDictionary *profiles = PLProfiles.current.profiles;
    NSMutableArray *lines = [NSMutableArray array];
    for (NSString *name in profiles) {
        NSDictionary *profile = profiles[name];
        if (![profile isKindOfClass:NSDictionary.class]) {
            continue;
        }
        NSString *versionId = profile[@"lastVersionId"] ?: @"";
        NSString *gameDir = profile[@"gameDir"] ?: @".";
        BOOL isModpack = [gameDir containsString:@"custom_gamedir"];
        [lines addObject:[NSString stringWithFormat:@"%@\t%@\t%d", name, versionId, isModpack ? 1 : 0]];
    }
    [NSUserDefaults.standardUserDefaults setObject:[lines componentsJoinedByString:@"\n"]
                                           forKey:@"verse.profiles.list"];
}

#pragma mark - 联机
- (void)handleLanInfo {
    [NSUserDefaults.standardUserDefaults setObject:[[self localIPv4Addresses] componentsJoinedByString:@"\n"]
                                           forKey:@"verse.lan.ips"];
}

- (NSArray<NSString *> *)localIPv4Addresses {
    NSMutableArray<NSString *> *result = [NSMutableArray array];
    struct ifaddrs *interfaces = NULL;
    if (getifaddrs(&interfaces) != 0) {
        return result;
    }
    for (struct ifaddrs *addr = interfaces; addr != NULL; addr = addr->ifa_next) {
        if (addr->ifa_addr == NULL || addr->ifa_addr->sa_family != AF_INET) {
            continue;
        }
        if ((addr->ifa_flags & IFF_LOOPBACK) || !(addr->ifa_flags & IFF_UP)) {
            continue;
        }
        char buffer[INET_ADDRSTRLEN];
        struct sockaddr_in *sin = (struct sockaddr_in *)addr->ifa_addr;
        if (inet_ntop(AF_INET, &sin->sin_addr, buffer, sizeof(buffer)) != NULL) {
            NSString *ip = [NSString stringWithUTF8String:buffer];
            if (ip.length > 0 && ![result containsObject:ip]) {
                [result addObject:ip];
            }
        }
    }
    freeifaddrs(interfaces);
    return result;
}

- (void)shareLatestLog {
    NSString *home = [NSString stringWithUTF8String:getenv("AME_HOME") ?: ""];
    NSArray *candidates = @[
        [home stringByAppendingPathComponent:@"latestlog.txt"],
        [NSString stringWithFormat:@"%s/logs/latest.log", getenv("GAME_DIR") ?: ""]
    ];
    NSURL *fileURL = nil;
    for (NSString *path in candidates) {
        if (path.length > 0 && [NSFileManager.defaultManager fileExistsAtPath:path]) {
            fileURL = [NSURL fileURLWithPath:path];
            break;
        }
    }
    UIActivityViewController *controller = fileURL != nil
        ? [[UIActivityViewController alloc] initWithActivityItems:@[fileURL] applicationActivities:nil]
        : [[UIActivityViewController alloc] initWithActivityItems:@[@"暂未找到联机日志"] applicationActivities:nil];
    UIViewController *presenter = [self presentingController];
    controller.popoverPresentationController.sourceView = presenter.view;
    controller.popoverPresentationController.sourceRect = CGRectMake(
        presenter.view.bounds.size.width / 2, presenter.view.bounds.size.height / 2, 1, 1);
    [presenter presentViewController:controller animated:YES completion:nil];
}

#pragma mark - 反馈截图/视频选择

- (void)handlePickMedia {
    UIDocumentPickerViewController *picker =
        [[UIDocumentPickerViewController alloc] initForOpeningContentTypes:@[UTTypeImage, UTTypeMovie]
                                                                    asCopy:YES];
    picker.allowsMultipleSelection = YES;
    picker.delegate = self;
    [[self presentingController] presentViewController:picker animated:YES completion:nil];
}

- (void)documentPicker:(UIDocumentPickerViewController *)controller
    didPickDocumentsAtURLs:(NSArray<NSURL *> *)urls {
    NSMutableArray<NSString *> *lines = [NSMutableArray array];
    for (NSURL *url in urls) {
        NSString *path = url.path;
        if (path.length == 0) continue;
        NSError *error = nil;
        NSDictionary *attrs = [NSFileManager.defaultManager attributesOfItemAtPath:path error:&error];
        if (error != nil) continue;
        unsigned long long size = [attrs[NSFileSize] unsignedLongLongValue];
        if (size == 0 || size > 20ULL * 1024 * 1024) continue;
        NSString *name = url.lastPathComponent ?: @"attachment";
        [lines addObject:[NSString stringWithFormat:@"%@\t%@\t%llu", path, name, size]];
    }
    verse_post_event(@{@"action": @"feedback.media",
                       @"items": [lines componentsJoinedByString:@"\n"]});
}

- (void)documentPickerWasCancelled:(UIDocumentPickerViewController *)controller {
    verse_post_event(@{@"action": @"feedback.media", @"items": @""});
}

#pragma mark - ASWebAuthenticationPresentationContextProviding

- (ASPresentationAnchor)presentationAnchorForWebAuthenticationSession:(ASWebAuthenticationSession *)session {
    return mainWindow ?: UIApplication.sharedApplication.windows.firstObject;
}

@end
