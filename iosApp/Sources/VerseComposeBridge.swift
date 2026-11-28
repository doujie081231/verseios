import UIKit
import VerseIOS

/// 把 Compose Multiplatform 的根控制器暴露给 ObjC 层（SceneDelegate）。
/// 引擎（Amethyst）继续负责 JVM / 渲染 / 安装，UI 完全由共享层绘制。
@objc(VerseComposeBridge)
public final class VerseComposeBridge: NSObject {
    @objc public static func makeRootViewController() -> UIViewController {
        MainViewControllerKt.MainViewController()
    }
}
