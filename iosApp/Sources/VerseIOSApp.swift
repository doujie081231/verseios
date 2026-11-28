import SwiftUI
import VerseIOS

@main
struct VerseIOSApp: App {
    var body: some Scene {
        WindowGroup {
            ComposeRoot()
                .ignoresSafeArea()
        }
    }
}

/// 承载 Compose Multiplatform 的根控制器：页面代码全部在共享层，Swift 只做壳。
struct ComposeRoot: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
