import SwiftUI

/// Creates the app's long-lived objects and connects the features, which do not know each other.
@MainActor
final class AppModel {
    let api: APIClient
    let media: MediaStore
    let session: Session
    let money = MoneyVisibility()
    let router = Router()
    let suggestions: SuggestionEngine
    let arrivals = ShareArrivals()
    let categories: CategoryStore
    let capture: CaptureFlow
    let push: PushNotifications
    let lock = AppLock()
    let lockCover = LockCover()
    let appearance = AppearanceController()
    /// A tapped notification waits here until someone is signed in and the app is unlocked.
    private var pendingRoute: NotificationRoute?
    /// The day the screens were last loaded for.
    private var shownDay = LocalDay.today

    init() {
        #if DEBUG
        // UI tests start signed out and with default settings.
        if ProcessInfo.processInfo.arguments.contains("-reset") { Self.reset() }
        #endif
        let tokens = KeychainTokenStore()
        api = APIClient(baseURL: AppConfiguration.current.apiBaseURL, tokens: tokens)
        media = MediaStore(api: api)
        session = Session(api: api, tokens: tokens)
        suggestions = SuggestionEngine(api: api)
        categories = CategoryStore(api: api)
        capture = CaptureFlow(router: router, suggestions: suggestions, arrivals: arrivals, media: media)
        push = PushNotifications(api: api)

        push.onOpen = { [weak self] route in
            self?.pendingRoute = route
            self?.openPendingRoute()
        }
        session.onBeforeLogout { [push] in await push.unregister() }
        session.onAfterLogout { [weak self] in
            guard let self else { return }
            capture.reset()
            router.reset()
            push.signedOut()
            arrivals.clear()
            suggestions.clear()
            categories.clear()
            appearance.set(.system)
            await lock.setEnabled(false)
            await media.clear()
        }
    }

    var isOpen: Bool { session.isSignedIn && !lock.isLocked }

    func signedIn() async {
        await session.loadUserIfMissing()
        guard let user = session.user else { return }
        async let configuration: Void = suggestions.load(userID: user.id)
        async let device: Void = push.signedIn()
        async let settings: Void = syncAppearance()
        _ = await (configuration, device, settings)
    }

    func becameActive() async {
        arrivals.check()
        // Kept in memory overnight, the screens would call yesterday's figures today's.
        if shownDay != .today {
            shownDay = .today
            router.dataChanged()
        }
        lock.refreshAvailability()
        if session.isSignedIn { await lock.unlockOnReturn() }
        await push.refresh()
        if session.isSignedIn {
            if session.user == nil { await signedIn() } else { await suggestions.refresh() }
        }
    }

    func openPendingRoute() {
        guard isOpen, let route = pendingRoute else { return }
        pendingRoute = nil
        router.open(route)
    }

    /// Shows a shared photo as soon as nothing unsaved is in the way. The review screen asks
    /// itself when there is.
    func openSharedPhoto() {
        guard isOpen, !router.editorHasChanges, let image = arrivals.waiting else { return }
        switch ArrivalDecision(draft: capture.draft) {
        case .open, .replace:
            router.settings = nil
            capture.review(shared: image)
        case .ask, .wait: break
        }
    }

    private func syncAppearance() async {
        guard let settings: Settings = try? await api.send(.get, "/profile/settings") else { return }
        appearance.set(settings.appearance)
    }

    #if DEBUG
    private static func reset() {
        KeychainTokenStore().save(nil)
        if let domain = Bundle.main.bundleIdentifier { UserDefaults.standard.removePersistentDomain(forName: domain) }
    }
    #endif
}
