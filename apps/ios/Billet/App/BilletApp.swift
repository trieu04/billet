import SwiftUI

@main
struct BilletApp: App {
    @UIApplicationDelegateAdaptor private var delegate: AppDelegate

    var body: some Scene {
        WindowGroup {
            RootView(model: delegate.model)
                .environment(\.apiClient, delegate.model.api)
                .environment(\.mediaStore, delegate.model.media)
                .environment(delegate.model.session)
                .environment(delegate.model.money)
                .environment(delegate.model.router)
                .environment(delegate.model.suggestions)
                .environment(delegate.model.arrivals)
                .environment(delegate.model.categories)
                .environment(delegate.model.capture)
                .environment(delegate.model.push)
                .environment(delegate.model.lock)
                .environment(delegate.model.appearance)
        }
    }
}

final class AppDelegate: NSObject, UIApplicationDelegate {
    let model = AppModel()

    func application(
        _ application: UIApplication, didFinishLaunchingWithOptions options: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        model.push.configure()
        return true
    }

    func application(_ application: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        model.push.didRegister(deviceToken)
    }
}
