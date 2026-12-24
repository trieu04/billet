import SwiftUI

struct RootView: View {
    let model: AppModel
    @Environment(\.scenePhase) private var scenePhase
    @Environment(Session.self) private var session
    @Environment(AppLock.self) private var lock

    var body: some View {
        ZStack {
            switch session.state {
            case .restoring:
                Wordmark(height: 44).frame(maxWidth: .infinity, maxHeight: .infinity).canvas()
            case .signedOut:
                LoginScreen().transition(.opacity)
            case .signedIn:
                // Nothing private is built before the app is unlocked.
                if lock.isLocked {
                    LockScreen().transition(.opacity)
                } else {
                    MainView(model: model).transition(.opacity)
                }
            }
        }
        .animation(.easeInOut(duration: 0.25), value: session.state)
        .task { await session.restore() }
        .onAppear { model.appearance.apply() }
        .onChange(of: scenePhase, initial: true) { _, phase in
            switch phase {
            case .active: Task { await model.becameActive() }
            case .background: lock.didEnterBackground()
            default: break
            }
        }
        .onChange(of: session.state) { _, state in
            guard state == .signedIn else { return }
            Task {
                if lock.isLocked { await lock.unlock() }
                await model.signedIn()
            }
        }
        // The share extension opens `billet://`; the photo itself is read from the shared inbox.
        .onOpenURL { _ in model.arrivals.check() }
    }
}

/// The signed-in app: three tabs and what is presented over them.
private struct MainView: View {
    let model: AppModel
    @Environment(\.apiClient) private var api
    @Environment(Router.self) private var router
    @Environment(Session.self) private var session
    @Environment(CaptureFlow.self) private var flow
    @Environment(ShareArrivals.self) private var arrivals
    @State private var showsIntro = false
    @State private var afterIntro: IntroScreen.Outcome?

    var body: some View {
        @Bindable var router = router
        TabView(selection: $router.tab) {
            Tab("Bảng", systemImage: "square.grid.3x3.fill", value: AppTab.calendar) { stack(.calendar) { CalendarScreen() } }
            Tab("Nhật ký", systemImage: "photo.on.rectangle.angled", value: AppTab.journal) { stack(.journal) { JournalScreen() } }
            Tab("Thống kê", systemImage: "chart.bar.fill", value: AppTab.statistics) { stack(.statistics) { StatisticsScreen() } }
        }
        .tint(Theme.link)
        .fullScreenCover(isPresented: $router.isCapturing, onDismiss: router.captureDidClose) { CaptureScreen() }
        .sheet(item: $router.settings, onDismiss: router.dataChanged) { SettingsSheet(section: $0.section) }
        .fullScreenCover(isPresented: $showsIntro, onDismiss: introDidClose) {
            IntroScreen { outcome in
                afterIntro = outcome
                showsIntro = false
            }
        }
        .onChange(of: arrivals.waiting, initial: true) { model.openSharedPhoto() }
        .onChange(of: flow.draft) { model.openSharedPhoto() }
        .onAppear { model.openPendingRoute() }
        .task(id: session.user?.id) { await checkIntro() }
    }

    private func stack(_ tab: AppTab, @ViewBuilder root: () -> some View) -> some View {
        NavigationStack(path: Binding(get: { router.paths[tab] ?? [] }, set: { router.paths[tab] = $0 })) {
            root().navigationDestination(for: Route.self) { route in
                switch route {
                case .expense(let id): ExpenseDetailScreen(id: id)
                case .search: SearchScreen()
                case .profile: ProfileScreen()
                case .suggestions: SuggestionSettingsScreen()
                }
            }
        }
    }

    private func checkIntro() async {
        guard let user = session.user, OnboardingFlags(userID: user.id).date(.introDone) == nil,
              let profile: Profile = try? await api.send(.get, "/profile")
        else { return }
        showsIntro = IntroGate.shouldShow(
            completedAt: profile.settings.introCompletedAt, expenseCount: profile.expenseCount, doneOnDevice: false,
            sharePending: arrivals.waiting != nil || router.isCapturing)
    }

    private func introDidClose() {
        // The local mark covers a failed request; the server's follows the account elsewhere.
        if let user = session.user { OnboardingFlags(userID: user.id).mark(.introDone) }
        Task { try? await api.updateSettings(SettingsPatch(introCompleted: true)) }
        switch afterIntro {
        case .capture: router.capture()
        case .manual: flow.enterManually()
        case .skip, nil: break
        }
        afterIntro = nil
    }
}
