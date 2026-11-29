#import <UIKit/UIKit.h>
#import "VerseLauncherIOS-Swift.h"

// 定义在 Amethyst 的 UIKit+hook.m 中：引擎各处的 UI 切换都依赖它
extern __weak UIWindow *mainWindow;
extern void CallbackBridge_pauseGameIfNeed(void);

/// 启动入口：Amethyst 的 main.m 完成 AME_HOME、Prefs、JIT 等初始化后，
/// 由这里把窗口根控制器换成我们的 Compose UI。
@interface VerseSceneDelegate : UIResponder <UIWindowSceneDelegate>
@property (strong, nonatomic) UIWindow *window;
@end

@implementation VerseSceneDelegate

- (void)scene:(UIScene *)scene willConnectToSession:(UISceneSession *)session options:(UISceneConnectionOptions *)connectionOptions {
    NSLog(@"[VerseScene] willConnect sessionRole=%@", session.role);
    UIWindowScene *windowScene = (UIWindowScene *)scene;
    self.window = [[UIWindow alloc] initWithWindowScene:windowScene];
    self.window.frame = windowScene.coordinateSpace.bounds;
    mainWindow = self.window;
    self.window.rootViewController = [VerseComposeBridge makeRootViewController];
    [self.window makeKeyAndVisible];
}

- (void)sceneDidEnterBackground:(UIScene *)scene {
    CallbackBridge_pauseGameIfNeed();
}

// 返回 nil：本应用没有需要恢复的 NSUserActivity，避免系统在恢复阶段走 SwiftUI 的断言路径
- (NSUserActivity *)stateRestorationActivityForScene:(UIScene *)scene {
    return nil;
}

@end
