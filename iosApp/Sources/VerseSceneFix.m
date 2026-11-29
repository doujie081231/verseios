#import <UIKit/UIKit.h>

#import "AppDelegate.h"

// 定义在 VerseSceneDelegate.m
@interface VerseSceneDelegate : UIResponder <UIWindowSceneDelegate>
@end

/**
 * iOS 26/27 兼容：Amethyst 的 AppDelegate 用
 * `initWithName:sessionRole:` 返回 scene 配置，但没有显式设置 delegateClass。
 * 新系统在配置缺少 delegate 时会落到系统 SwiftUI 的 AppSceneDelegate，
 * 后者在状态恢复阶段直接断言（AppSceneDelegate.sceneItem(flush:)），
 * 表现为启动即黑屏/闪退。这里显式绑定我们自己的 SceneDelegate。
 */
@implementation AppDelegate (VerseSceneFix)

- (UISceneConfiguration *)application:(UIApplication *)application
    configurationForConnectingSceneSession:(UISceneSession *)connectingSceneSession
    options:(UISceneConnectionOptions *)options {
    UISceneConfiguration *configuration =
        [[UISceneConfiguration alloc] initWithName:@"Default Configuration"
                                      sessionRole:connectingSceneSession.role];
    configuration.delegateClass = [VerseSceneDelegate class];
    NSLog(@"[VerseScene] configurationForConnecting role=%@ delegate=%@",
          connectingSceneSession.role, NSStringFromClass(configuration.delegateClass));
    return configuration;
}

@end
