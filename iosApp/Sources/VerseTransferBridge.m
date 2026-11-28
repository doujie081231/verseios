#import <UIKit/UIKit.h>
#import <UniformTypeIdentifiers/UniformTypeIdentifiers.h>
#import <CommonCrypto/CommonDigest.h>
#import <sys/socket.h>
#import <sys/select.h>
#import <sys/time.h>
#import <sys/stat.h>
#import <netinet/in.h>
#import <arpa/inet.h>
#import <unistd.h>
#import <fcntl.h>
#import <errno.h>
#import <string.h>
#import <stdlib.h>

static NSString *const kVerseHostRequest = @"VerseHostRequest";
static NSString *const kVerseHostEvent = @"VerseHostEvent";

static NSString *const kSignalBase = @"http://124.223.80.73:8746";
static const char kMagic[8] = {'V', 'X', 'F', 'E', 'R', '0', '1', 0};
static const size_t kChunkSize = 256 * 1024;

extern __weak UIWindow *mainWindow;

static void verse_event(NSDictionary *info) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [NSNotificationCenter.defaultCenter postNotificationName:kVerseHostEvent
                                                          object:nil
                                                        userInfo:info];
    });
}

#pragma mark - Socket / 文件工具

static BOOL verse_send_all(int fd, const void *buf, size_t len) {
    const unsigned char *p = buf;
    size_t sent = 0;
    while (sent < len) {
        ssize_t n = send(fd, p + sent, len - sent, 0);
        if (n <= 0) {
            return NO;
        }
        sent += (size_t)n;
    }
    return YES;
}

static BOOL verse_recv_all(int fd, void *buf, size_t len) {
    unsigned char *p = buf;
    size_t received = 0;
    while (received < len) {
        ssize_t n = recv(fd, p + received, len - received, 0);
        if (n <= 0) {
            return NO;
        }
        received += (size_t)n;
    }
    return YES;
}

static void verse_put_u32(NSMutableData *data, uint32_t value) {
    unsigned char bytes[4];
    bytes[0] = (value >> 24) & 0xff;
    bytes[1] = (value >> 16) & 0xff;
    bytes[2] = (value >> 8) & 0xff;
    bytes[3] = value & 0xff;
    [data appendBytes:bytes length:4];
}

static void verse_put_u64(NSMutableData *data, uint64_t value) {
    unsigned char bytes[8];
    for (int i = 7; i >= 0; i--) {
        bytes[i] = value & 0xff;
        value >>= 8;
    }
    [data appendBytes:bytes length:8];
}

static uint32_t verse_read_u32(const unsigned char *bytes) {
    return ((uint32_t)bytes[0] << 24) | ((uint32_t)bytes[1] << 16) |
           ((uint32_t)bytes[2] << 8) | (uint32_t)bytes[3];
}

static uint64_t verse_read_u64(const unsigned char *bytes) {
    uint64_t value = 0;
    for (int i = 0; i < 8; i++) {
        value = (value << 8) | bytes[i];
    }
    return value;
}

static int verse_connect(const char *ip, int port, int timeoutSeconds) {
    int fd = socket(AF_INET, SOCK_STREAM, 0);
    if (fd < 0) {
        return -1;
    }
    struct sockaddr_in addr;
    memset(&addr, 0, sizeof(addr));
    addr.sin_family = AF_INET;
    addr.sin_port = htons(port);
    if (inet_pton(AF_INET, ip, &addr.sin_addr) != 1) {
        close(fd);
        return -1;
    }

    int flags = fcntl(fd, F_GETFL, 0);
    fcntl(fd, F_SETFL, flags | O_NONBLOCK);
    int result = connect(fd, (struct sockaddr *)&addr, sizeof(addr));
    if (result < 0 && errno == EINPROGRESS) {
        fd_set writable;
        FD_ZERO(&writable);
        FD_SET(fd, &writable);
        struct timeval tv = {timeoutSeconds, 0};
        result = select(fd + 1, NULL, &writable, NULL, &tv);
        if (result <= 0) {
            close(fd);
            return -1;
        }
        int error = 0;
        socklen_t errorLen = sizeof(error);
        getsockopt(fd, SOL_SOCKET, SO_ERROR, &error, &errorLen);
        if (error != 0) {
            close(fd);
            return -1;
        }
    } else if (result < 0) {
        close(fd);
        return -1;
    }
    fcntl(fd, F_SETFL, flags);

    struct timeval timeout = {timeoutSeconds, 0};
    setsockopt(fd, SOL_SOCKET, SO_RCVTIMEO, &timeout, sizeof(timeout));
    setsockopt(fd, SOL_SOCKET, SO_SNDTIMEO, &timeout, sizeof(timeout));
    return fd;
}

static NSDictionary *verse_http_json(NSString *method, NSString *urlString, NSDictionary *body) {
    NSURL *url = [NSURL URLWithString:urlString];
    if (url == nil) {
        return @{};
    }
    NSMutableURLRequest *request = [NSMutableURLRequest requestWithURL:url];
    request.HTTPMethod = method;
    request.timeoutInterval = 20;
    if (body != nil) {
        request.HTTPBody = [NSJSONSerialization dataWithJSONObject:body options:0 error:nil];
        [request setValue:@"application/json" forHTTPHeaderField:@"Content-Type"];
    }
    dispatch_semaphore_t sema = dispatch_semaphore_create(0);
    __block NSDictionary *result = nil;
    [[NSURLSession.sharedSession dataTaskWithRequest:request
                                  completionHandler:^(NSData *data, NSURLResponse *response, NSError *error) {
        if (data.length > 0) {
            id object = [NSJSONSerialization JSONObjectWithData:data options:0 error:nil];
            if ([object isKindOfClass:NSDictionary.class]) {
                result = object;
            }
        }
        dispatch_semaphore_signal(sema);
    }] resume];
    dispatch_semaphore_wait(sema, dispatch_time(DISPATCH_TIME_NOW, 30 * NSEC_PER_SEC));
    return result ?: @{};
}

static NSString *verse_sha256_of_file(NSString *path, unsigned char digest[CC_SHA256_DIGEST_LENGTH]) {
    NSFileHandle *handle = [NSFileHandle fileHandleForReadingAtPath:path];
    if (handle == nil) {
        return nil;
    }
    CC_SHA256_CTX ctx;
    CC_SHA256_Init(&ctx);
    while (YES) {
        @autoreleasepool {
            NSData *chunk = [handle readDataOfLength:kChunkSize];
            if (chunk.length == 0) {
                break;
            }
            CC_SHA256_Update(&ctx, chunk.bytes, (CC_LONG)chunk.length);
        }
    }
    [handle closeFile];
    CC_SHA256_Final(digest, &ctx);
    NSMutableString *hex = [NSMutableString stringWithCapacity:64];
    for (int i = 0; i < CC_SHA256_DIGEST_LENGTH; i++) {
        [hex appendFormat:@"%02x", digest[i]];
    }
    return hex;
}

#pragma mark - 桥本体

@interface VerseTransferBridge : NSObject <UIDocumentPickerDelegate>
+ (instancetype)shared;
@end

@implementation VerseTransferBridge

+ (instancetype)shared {
    static VerseTransferBridge *bridge;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        bridge = [VerseTransferBridge new];
    });
    return bridge;
}

+ (void)load {
    [NSNotificationCenter.defaultCenter addObserver:[self shared]
                                           selector:@selector(handleRequest:)
                                               name:kVerseHostRequest
                                             object:nil];
}

- (UIViewController *)presentingController {
    UIViewController *root = mainWindow.rootViewController;
    while (root.presentedViewController != nil) {
        root = root.presentedViewController;
    }
    return root;
}

- (void)handleRequest:(NSNotification *)notification {
    NSMutableDictionary *info = (NSMutableDictionary *)notification.userInfo;
    NSString *action = info[@"action"];
    if (![action isKindOfClass:NSString.class]) {
        return;
    }
    if ([action isEqualToString:@"transfer.pickFile"]) {
        dispatch_async(dispatch_get_main_queue(), ^{
            [self presentFilePicker];
        });
    } else if ([action isEqualToString:@"transfer.pickDir"]) {
        dispatch_async(dispatch_get_main_queue(), ^{
            [self presentDirectoryPicker];
        });
    } else if ([action isEqualToString:@"transfer.send"]) {
        NSString *path = info[@"path"];
        NSString *name = info[@"name"] ?: path.lastPathComponent;
        if (path.length > 0) {
            [self startSend:path name:name];
        }
    } else if ([action isEqualToString:@"transfer.receive"]) {
        NSString *code = info[@"code"];
        NSString *dir = info[@"dir"];
        if (code.length > 0 && dir.length > 0) {
            [self startReceive:code directory:dir];
        }
    }
}

#pragma mark 选择器

- (void)presentFilePicker {
    UIDocumentPickerViewController *picker =
        [[UIDocumentPickerViewController alloc] initForOpeningContentTypes:@[UTTypeItem]
                                                                  asCopy:YES];
    picker.delegate = self;
    picker.allowsMultipleSelection = NO;
    [[self presentingController] presentViewController:picker animated:YES completion:nil];
}

- (void)documentPicker:(UIDocumentPickerViewController *)controller didPickDocumentsAtURLs:(NSArray<NSURL *> *)urls {
    NSURL *url = urls.firstObject;
    if (url == nil) {
        verse_event(@{@"action": @"transfer.pickCancelled"});
        return;
    }
    NSString *name = url.lastPathComponent ?: @"file";
    NSString *destination = [NSTemporaryDirectory() stringByAppendingPathComponent:name];
    NSFileManager *fm = NSFileManager.defaultManager;
    [fm removeItemAtPath:destination error:nil];
    NSError *error = nil;
    if ([fm copyItemAtPath:url.path toPath:destination error:&error]) {
        verse_event(@{@"action": @"transfer.filePicked", @"path": destination, @"name": name});
    } else {
        verse_event(@{@"action": @"transfer.send.state", @"error": error.localizedDescription ?: @"无法读取所选文件"});
    }
}

- (void)documentPickerWasCancelled:(UIDocumentPickerViewController *)controller {
    verse_event(@{@"action": @"transfer.pickCancelled"});
}

- (void)presentDirectoryPicker {
    NSFileManager *fm = NSFileManager.defaultManager;
    NSArray *documents = NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, YES);
    NSString *documentsPath = documents.firstObject ?: NSTemporaryDirectory();
    NSString *appDir = [documentsPath stringByAppendingPathComponent:@"Transfer"];
    NSString *gameDir = [NSString stringWithFormat:@"%s/transfer", getenv("GAME_DIR") ?: ""];
    [fm createDirectoryAtPath:appDir withIntermediateDirectories:YES attributes:nil error:nil];
    if (getenv("GAME_DIR") != NULL) {
        [fm createDirectoryAtPath:gameDir withIntermediateDirectories:YES attributes:nil error:nil];
    }

    UIAlertController *sheet = [UIAlertController alertControllerWithTitle:@"选择保存位置"
                                                                   message:nil
                                                            preferredStyle:UIAlertControllerStyleActionSheet];
    __weak typeof(self) weakSelf = self;
    [sheet addAction:[UIAlertAction actionWithTitle:@"App 文档目录" style:UIAlertActionStyleDefault handler:^(UIAlertAction *action) {
        [weakSelf pickDirectory:appDir label:@"App 文档目录"];
    }]];
    if (getenv("GAME_DIR") != NULL) {
        [sheet addAction:[UIAlertAction actionWithTitle:@"游戏目录" style:UIAlertActionStyleDefault handler:^(UIAlertAction *action) {
            [weakSelf pickDirectory:gameDir label:@"游戏目录"];
        }]];
    }
    [sheet addAction:[UIAlertAction actionWithTitle:@"取消" style:UIAlertActionStyleCancel handler:nil]];
    UIViewController *presenter = [self presentingController];
    sheet.popoverPresentationController.sourceView = presenter.view;
    sheet.popoverPresentationController.sourceRect = CGRectMake(
        presenter.view.bounds.size.width / 2, presenter.view.bounds.size.height / 2, 1, 1);
    [presenter presentViewController:sheet animated:YES completion:nil];
}

- (void)pickDirectory:(NSString *)path label:(NSString *)label {
    [NSUserDefaults.standardUserDefaults setObject:path forKey:@"verse.transferSaveDir"];
    [NSUserDefaults.standardUserDefaults setObject:label forKey:@"verse.transferSaveLabel"];
    verse_event(@{@"action": @"transfer.dirPicked", @"path": path, @"label": label});
}

#pragma mark 发送

- (void)startSend:(NSString *)path name:(NSString *)name {
    dispatch_async(dispatch_get_global_queue(QOS_CLASS_UTILITY, 0), ^{
        NSDictionary *attributes = [NSFileManager.defaultManager attributesOfItemAtPath:path error:nil];
        unsigned long long size = [attributes[NSFileSize] unsignedLongLongValue];
        if (size == 0) {
            verse_event(@{@"action": @"transfer.send.state", @"error": @"所选文件为空"});
            return;
        }
        unsigned char digest[CC_SHA256_DIGEST_LENGTH];
        NSString *hash = verse_sha256_of_file(path, digest);
        if (hash == nil) {
            verse_event(@{@"action": @"transfer.send.state", @"error": @"无法读取所选文件"});
            return;
        }

        int server = socket(AF_INET, SOCK_STREAM, 0);
        if (server < 0) {
            verse_event(@{@"action": @"transfer.send.state", @"error": @"无法创建监听端口"});
            return;
        }
        int reuse = 1;
        setsockopt(server, SOL_SOCKET, SO_REUSEADDR, &reuse, sizeof(reuse));
        struct sockaddr_in addr;
        memset(&addr, 0, sizeof(addr));
        addr.sin_family = AF_INET;
        addr.sin_addr.s_addr = INADDR_ANY;
        addr.sin_port = 0;
        if (bind(server, (struct sockaddr *)&addr, sizeof(addr)) != 0 ||
            listen(server, 1) != 0) {
            close(server);
            verse_event(@{@"action": @"transfer.send.state", @"error": @"无法创建监听端口"});
            return;
        }
        socklen_t addrLen = sizeof(addr);
        getsockname(server, (struct sockaddr *)&addr, &addrLen);
        int port = ntohs(addr.sin_port);

        NSDictionary *response = verse_http_json(@"POST",
            [kSignalBase stringByAppendingString:@"/api/transfer/register"],
            @{
                @"fileName": name,
                @"fileSize": @(size),
                @"fileHash": hash,
                @"port": @(port),
                @"activationKey": @"",
                @"deviceId": UIDevice.currentDevice.identifierForVendor.UUIDString ?: @"ios-device"
            });
        NSString *code = response[@"code"];
        if (![code isKindOfClass:NSString.class] || code.length == 0) {
            close(server);
            NSString *message = response[@"error"] ?: @"生成识别码失败";
            verse_event(@{@"action": @"transfer.send.state", @"error": message});
            return;
        }
        verse_event(@{
            @"action": @"transfer.send.state",
            @"code": code,
            @"status": @"等待对方连接（识别码 10 分钟内有效）",
            @"progress": @(-1)
        });

        fd_set readSet;
        FD_ZERO(&readSet);
        FD_SET(server, &readSet);
        struct timeval wait = {600, 0};
        int ready = select(server + 1, &readSet, NULL, NULL, &wait);
        if (ready <= 0) {
            close(server);
            verse_event(@{@"action": @"transfer.send.state", @"error": @"等待连接超时，识别码已失效"});
            return;
        }
        int client = accept(server, NULL, NULL);
        close(server);
        if (client < 0) {
            verse_event(@{@"action": @"transfer.send.state", @"error": @"连接失败"});
            return;
        }
        struct timeval timeout = {30, 0};
        setsockopt(client, SOL_SOCKET, SO_RCVTIMEO, &timeout, sizeof(timeout));
        setsockopt(client, SOL_SOCKET, SO_SNDTIMEO, &timeout, sizeof(timeout));

        verse_event(@{@"action": @"transfer.send.state", @"status": @"对方已连接，传输中", @"progress": @(0)});

        NSData *nameData = [name dataUsingEncoding:NSUTF8StringEncoding];
        NSMutableData *header = [NSMutableData data];
        [header appendBytes:kMagic length:8];
        verse_put_u32(header, (uint32_t)nameData.length);
        [header appendData:nameData];
        verse_put_u64(header, size);
        [header appendBytes:digest length:CC_SHA256_DIGEST_LENGTH];
        if (!verse_send_all(client, header.bytes, header.length)) {
            close(client);
            verse_event(@{@"action": @"transfer.send.state", @"error": @"发送协议头失败"});
            return;
        }

        NSFileHandle *handle = [NSFileHandle fileHandleForReadingAtPath:path];
        unsigned long long sent = 0;
        NSTimeInterval lastEvent = 0;
        while (sent < size) {
            @autoreleasepool {
                NSData *chunk = [handle readDataOfLength:kChunkSize];
                if (chunk.length == 0) {
                    break;
                }
                if (!verse_send_all(client, chunk.bytes, chunk.length)) {
                    [handle closeFile];
                    close(client);
                    verse_event(@{@"action": @"transfer.send.state", @"error": @"发送中断，连接已断开"});
                    return;
                }
                sent += chunk.length;
                NSTimeInterval now = NSDate.date.timeIntervalSince1970;
                if (now - lastEvent > 0.12 || sent == size) {
                    lastEvent = now;
                    verse_event(@{
                        @"action": @"transfer.send.state",
                        @"status": @"对方已连接，传输中",
                        @"progress": @((double)sent / (double)size)
                    });
                }
            }
        }
        [handle closeFile];

        unsigned char ack = 0;
        ssize_t got = recv(client, &ack, 1, 0);
        close(client);
        if (got == 1 && ack == 0x01) {
            verse_event(@{
                @"action": @"transfer.send.state",
                @"done": @YES,
                @"progress": @(1),
                @"message": @"传输完成，校验通过"
            });
        } else {
            verse_event(@{@"action": @"transfer.send.state", @"error": @"对端校验未通过，文件可能已损坏"});
        }
    });
}

#pragma mark 接收

- (void)startReceive:(NSString *)code directory:(NSString *)dir {
    dispatch_async(dispatch_get_global_queue(QOS_CLASS_UTILITY, 0), ^{
        NSString *normalized = [[code stringByReplacingOccurrencesOfString:@" " withString:@""] uppercaseString];
        NSString *lookupURL = [NSString stringWithFormat:@"%@/api/transfer/lookup?code=%@",
                               kSignalBase,
                               [normalized stringByAddingPercentEncodingWithAllowedCharacters:
                                   NSCharacterSet.URLQueryAllowedCharacterSet]];
        NSDictionary *response = verse_http_json(@"GET", lookupURL, nil);
        NSString *ip = response[@"ip"];
        int port = [response[@"port"] intValue];
        if (![ip isKindOfClass:NSString.class] || ip.length == 0 || port <= 0) {
            NSString *message = response[@"error"] ?: @"识别码不存在或已过期";
            verse_event(@{@"action": @"transfer.receive.state", @"error": message});
            return;
        }

        int client = verse_connect(ip.UTF8String, port, 10);
        if (client < 0) {
            verse_event(@{@"action": @"transfer.receive.state", @"error": @"无法连接发送方"});
            return;
        }

        unsigned char magic[8];
        if (!verse_recv_all(client, magic, 8) || memcmp(magic, kMagic, 8) != 0) {
            close(client);
            verse_event(@{@"action": @"transfer.receive.state", @"error": @"协议不匹配，对端不是 Verse 互传"});
            return;
        }
        unsigned char lengthBytes[4];
        if (!verse_recv_all(client, lengthBytes, 4)) {
            close(client);
            verse_event(@{@"action": @"transfer.receive.state", @"error": @"接收文件名失败"});
            return;
        }
        uint32_t nameLength = verse_read_u32(lengthBytes);
        if (nameLength == 0 || nameLength > 1024) {
            close(client);
            verse_event(@{@"action": @"transfer.receive.state", @"error": @"文件名长度异常"});
            return;
        }
        NSMutableData *nameData = [NSMutableData dataWithLength:nameLength];
        if (!verse_recv_all(client, nameData.mutableBytes, nameLength)) {
            close(client);
            verse_event(@{@"action": @"transfer.receive.state", @"error": @"接收文件名失败"});
            return;
        }
        NSString *fileName = [[NSString alloc] initWithData:nameData encoding:NSUTF8StringEncoding] ?: @"file";
        NSString *safeName = [fileName stringByReplacingOccurrencesOfString:@"\\" withString:@"/"].lastPathComponent;

        unsigned char sizeBytes[8];
        if (!verse_recv_all(client, sizeBytes, 8)) {
            close(client);
            verse_event(@{@"action": @"transfer.receive.state", @"error": @"接收文件大小失败"});
            return;
        }
        uint64_t size = verse_read_u64(sizeBytes);
        unsigned char expected[CC_SHA256_DIGEST_LENGTH];
        if (!verse_recv_all(client, expected, CC_SHA256_DIGEST_LENGTH)) {
            close(client);
            verse_event(@{@"action": @"transfer.receive.state", @"error": @"接收校验值失败"});
            return;
        }

        [NSFileManager.defaultManager createDirectoryAtPath:dir withIntermediateDirectories:YES attributes:nil error:nil];
        NSString *finalName = safeName.length > 0 ? safeName : @"file";
        NSString *destination = [dir stringByAppendingPathComponent:finalName];
        [NSFileManager.defaultManager removeItemAtPath:destination error:nil];
        if (![NSFileManager.defaultManager createFileAtPath:destination contents:nil attributes:nil]) {
            close(client);
            verse_event(@{@"action": @"transfer.receive.state", @"error": @"无法创建保存文件"});
            return;
        }
        NSFileHandle *handle = [NSFileHandle fileHandleForWritingAtPath:destination];
        if (handle == nil) {
            close(client);
            verse_event(@{@"action": @"transfer.receive.state", @"error": @"无法写入保存文件"});
            return;
        }

        CC_SHA256_CTX ctx;
        CC_SHA256_Init(&ctx);
        unsigned long long received = 0;
        BOOL failed = NO;
        NSTimeInterval lastEvent = 0;
        unsigned char *buffer = malloc(kChunkSize);
        while (received < size) {
            size_t want = (size_t)MIN((uint64_t)kChunkSize, size - received);
            if (!verse_recv_all(client, buffer, want)) {
                failed = YES;
                break;
            }
            @autoreleasepool {
                [handle writeData:[NSData dataWithBytes:buffer length:want]];
            }
            CC_SHA256_Update(&ctx, buffer, (CC_LONG)want);
            received += want;
            NSTimeInterval now = NSDate.date.timeIntervalSince1970;
            if (now - lastEvent > 0.12 || received == size) {
                lastEvent = now;
                verse_event(@{
                    @"action": @"transfer.receive.state",
                    @"progress": @((double)received / (double)size)
                });
            }
        }
        free(buffer);
        [handle closeFile];

        unsigned char actual[CC_SHA256_DIGEST_LENGTH];
        CC_SHA256_Final(actual, &ctx);
        BOOL verified = !failed && received == size && memcmp(actual, expected, CC_SHA256_DIGEST_LENGTH) == 0;
        unsigned char ack = verified ? 0x01 : 0x00;
        send(client, &ack, 1, 0);
        close(client);

        if (verified) {
            verse_event(@{
                @"action": @"transfer.receive.state",
                @"done": @YES,
                @"progress": @(1),
                @"message": [NSString stringWithFormat:@"接收完成：%@，校验通过", safeName]
            });
        } else {
            verse_event(@{
                @"action": @"transfer.receive.state",
                @"error": failed ? @"接收中断，数据不完整" : @"接收完成但校验未通过，文件可能已损坏"
            });
        }
    });
}

@end
