#import <UIKit/UIKit.h>
#import <UniformTypeIdentifiers/UniformTypeIdentifiers.h>

#import "LauncherPreferences.h"
#import "authenticator/BaseAuthenticator.h"
#import "utils.h"

static NSString *const kVerseHostRequest = @"VerseHostRequest";
static NSString *const kVerseHostEvent = @"VerseHostEvent";

extern __weak UIWindow *mainWindow;

static void verse_skin_event(BOOL success, NSString *message) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [NSNotificationCenter.defaultCenter postNotificationName:kVerseHostEvent
                                                          object:nil
                                                        userInfo:@{
            @"action": @"skin.result",
            @"success": @(success),
            @"message": message ?: @""
        }];
    });
}

/// 皮肤库：读取当前账户 UUID/是否在线，导入 PNG 并通过 Minecraft Services 上传换肤。
@interface VerseSkinBridge : NSObject <UIDocumentPickerDelegate>
+ (instancetype)shared;
@end

@implementation VerseSkinBridge

+ (instancetype)shared {
    static VerseSkinBridge *bridge;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        bridge = [VerseSkinBridge new];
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
    if ([action isEqualToString:@"skin.info"]) {
        [self refreshSkinInfo];
    } else if ([action isEqualToString:@"skin.upload"]) {
        dispatch_async(dispatch_get_main_queue(), ^{
            [self presentSkinPicker];
        });
    }
}

- (UIViewController *)presentingController {
    UIViewController *root = mainWindow.rootViewController;
    while (root.presentedViewController != nil) {
        root = root.presentedViewController;
    }
    return root;
}

- (void)refreshSkinInfo {
    NSString *name = getPrefObject(@"internal.selected_account");
    NSDictionary *data = nil;
    if (name.length > 0) {
        data = parseJSONFromFile([NSString stringWithFormat:@"%s/accounts/%@.json",
                                  getenv("AME_HOME"), name]);
    }
    NSString *uuid = data[@"profileId"];
    BOOL online = data[@"xboxGamertag"] != nil && data[@"accessToken"] != nil;
    NSUserDefaults *defaults = NSUserDefaults.standardUserDefaults;
    [defaults setBool:online forKey:@"verse.skin.online"];
    [defaults setObject:(uuid ?: @"") forKey:@"verse.skin.uuid"];
}

- (void)presentSkinPicker {
    UIDocumentPickerViewController *picker =
        [[UIDocumentPickerViewController alloc] initForOpeningContentTypes:@[UTTypePNG]
                                                                  asCopy:YES];
    picker.delegate = self;
    picker.allowsMultipleSelection = NO;
    [[self presentingController] presentViewController:picker animated:YES completion:nil];
}

- (void)documentPicker:(UIDocumentPickerViewController *)controller didPickDocumentsAtURLs:(NSArray<NSURL *> *)urls {
    NSURL *url = urls.firstObject;
    if (url == nil) {
        return;
    }
    NSData *data = [NSData dataWithContentsOfURL:url];
    if (data.length == 0) {
        verse_skin_event(NO, @"无法读取所选图片");
        return;
    }
    BaseAuthenticator *auth = BaseAuthenticator.current;
    if (auth == nil || auth.authData[@"accessToken"] == nil) {
        verse_skin_event(NO, @"离线账户不支持更换皮肤，请先登录微软账户");
        return;
    }
    [auth refreshTokenWithCallback:^(id status, BOOL success) {
        if (!success) {
            verse_skin_event(NO, @"登录已失效，请重新登录微软账户");
            return;
        }
        NSString *token = auth.authData[@"accessToken"];
        if (token.length == 0) {
            verse_skin_event(NO, @"未获取到登录凭证");
            return;
        }
        [self uploadSkinData:data token:token];
    }];
}

- (void)documentPickerWasCancelled:(UIDocumentPickerViewController *)controller {
    verse_skin_event(NO, @"已取消选择皮肤");
}

- (void)uploadSkinData:(NSData *)data token:(NSString *)token {
    NSString *boundary = @"VerseSkinBoundary7MA4YWxk";
    NSMutableData *body = [NSMutableData data];
    [body appendData:[[NSString stringWithFormat:
        @"--%@\r\nContent-Disposition: form-data; name=\"variant\"\r\n\r\nclassic\r\n", boundary]
        dataUsingEncoding:NSUTF8StringEncoding]];
    [body appendData:[[NSString stringWithFormat:
        @"--%@\r\nContent-Disposition: form-data; name=\"file\"; filename=\"skin.png\"\r\nContent-Type: image/png\r\n\r\n", boundary]
        dataUsingEncoding:NSUTF8StringEncoding]];
    [body appendData:data];
    [body appendData:[[NSString stringWithFormat:@"\r\n--%@--\r\n", boundary]
        dataUsingEncoding:NSUTF8StringEncoding]];

    NSMutableURLRequest *request =
        [NSMutableURLRequest requestWithURL:[NSURL URLWithString:
            @"https://api.minecraftservices.com/minecraft/profile/skins"]];
    request.HTTPMethod = @"POST";
    request.timeoutInterval = 30;
    [request setValue:[NSString stringWithFormat:@"multipart/form-data; boundary=%@", boundary]
   forHTTPHeaderField:@"Content-Type"];
    [request setValue:[NSString stringWithFormat:@"Bearer %@", token]
   forHTTPHeaderField:@"Authorization"];

    [[NSURLSession.sharedSession uploadTaskWithRequest:request fromData:body
        completionHandler:^(NSData *responseData, NSURLResponse *response, NSError *error) {
        NSInteger statusCode = [(NSHTTPURLResponse *)response statusCode];
        if (error == nil && (statusCode == 200 || statusCode == 204)) {
            verse_skin_event(YES, @"皮肤已更新，重新进入游戏生效");
        } else {
            NSString *message = nil;
            if (responseData.length > 0) {
                message = [[NSString alloc] initWithData:responseData encoding:NSUTF8StringEncoding];
            }
            verse_skin_event(NO, message ?: error.localizedDescription ?: @"上传皮肤失败");
        }
    }] resume];
}

@end
