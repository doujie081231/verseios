#import <Foundation/Foundation.h>

// sculk-ffi 的 C ABI（Rust 静态库，CI 里为 iosArm64 构建）
extern char *sculk_host(unsigned short mc_port);
extern char *sculk_join(const char *uri, unsigned short local_port);
extern char *sculk_state(void);
extern char *sculk_take_events(void);
extern char *sculk_last_error(void);
extern void sculk_stop(void);
extern void sculk_free_string(char *ptr);

static NSString *const kVerseHostRequest = @"VerseHostRequest";
static NSString *const kVerseTunnelEvent = @"VerseTunnelEvent";

/// 释放 Rust 返回的 C 字符串并转成 NSString
static NSString *verse_take_string(char *ptr) {
    if (ptr == NULL) {
        return nil;
    }
    NSString *value = [NSString stringWithUTF8String:ptr];
    sculk_free_string(ptr);
    return value ?: @"";
}

static void verse_tunnel_post_event(void) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [NSNotificationCenter.defaultCenter postNotificationName:kVerseTunnelEvent
                                                          object:nil
                                                        userInfo:nil];
    });
}

/**
 * 联机隧道桥：共享 UI 通过通知请求建房/加入/停止，
 * 原生层在后台队列调用 sculk Rust 内核（iroh/QUIC），
 * 状态与事件写入 NSUserDefaults，Kotlin 轮询时直接读取。
 */
@interface VerseTunnelBridge : NSObject
+ (instancetype)shared;
@end

@implementation VerseTunnelBridge

+ (instancetype)shared {
    static VerseTunnelBridge *bridge;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        bridge = [VerseTunnelBridge new];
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
    NSDictionary *info = notification.userInfo;
    NSString *action = info[@"action"];
    if (![action isKindOfClass:NSString.class]) {
        return;
    }

    if ([action isEqualToString:@"tunnel.host"]) {
        NSInteger port = [info[@"port"] integerValue];
        [NSUserDefaults.standardUserDefaults setObject:@"" forKey:@"verse.tunnel.log"];
        dispatch_async(dispatch_get_global_queue(QOS_CLASS_USER_INITIATED, 0), ^{
            char *result = sculk_host((unsigned short)port);
            if (result != NULL) {
                sculk_free_string(result);
            }
            [self refreshState];
            verse_tunnel_post_event();
        });
    } else if ([action isEqualToString:@"tunnel.join"]) {
        NSString *uri = info[@"uri"];
        NSInteger localPort = [info[@"localPort"] integerValue];
        [NSUserDefaults.standardUserDefaults setObject:@"" forKey:@"verse.tunnel.log"];
        dispatch_async(dispatch_get_global_queue(QOS_CLASS_USER_INITIATED, 0), ^{
            char *result = sculk_join(uri.UTF8String, (unsigned short)localPort);
            if (result != NULL) {
                sculk_free_string(result);
            }
            [self refreshState];
            verse_tunnel_post_event();
        });
    } else if ([action isEqualToString:@"tunnel.stop"]) {
        dispatch_async(dispatch_get_global_queue(QOS_CLASS_USER_INITIATED, 0), ^{
            sculk_stop();
            [self refreshState];
            verse_tunnel_post_event();
        });
    } else if ([action isEqualToString:@"tunnel.state"]) {
        [self refreshState];
    }
}

/// 读取内核状态与事件并写入 NSUserDefaults：
/// state = phase \t mode \t uri \t local_addr \t error \t peers
- (void)refreshState {
    @synchronized (self) {
        NSString *state = verse_take_string(sculk_state());
        NSString *events = verse_take_string(sculk_take_events());
        NSUserDefaults *defaults = NSUserDefaults.standardUserDefaults;
        [defaults setObject:(state.length > 0 ? state : @"idle\t\t\t\t\t0")
                     forKey:@"verse.tunnel.state"];
        if (events.length > 0) {
            NSString *old = [defaults stringForKey:@"verse.tunnel.log"] ?: @"";
            NSMutableArray<NSString *> *lines = [NSMutableArray array];
            for (NSString *line in [old componentsSeparatedByString:@"\n"]) {
                if (line.length > 0) {
                    [lines addObject:line];
                }
            }
            for (NSString *line in [events componentsSeparatedByString:@"\n"]) {
                if (line.length > 0) {
                    [lines addObject:line];
                }
            }
            while (lines.count > 40) {
                [lines removeObjectAtIndex:0];
            }
            [defaults setObject:[lines componentsJoinedByString:@"\n"]
                         forKey:@"verse.tunnel.log"];
        }
    }
}

@end
