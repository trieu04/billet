import Foundation
import Observation

enum AppTab: Hashable, CaseIterable { case calendar, journal, statistics }

enum Route: Hashable {
    case expense(id: String)
    case search, profile, suggestions
}

enum SettingsSection: String, Hashable { case budget, reminder, categories, export, profile, about }

enum LinkedPeriodKind: String { case week, month }

/// Where the app is and where it should go. Features navigate through it instead of knowing each
/// other's screens.
@MainActor @Observable
final class Router {
    struct SettingsRequest: Identifiable, Equatable {
        let id = UUID()
        var section: SettingsSection
    }

    struct JournalFocus: Equatable {
        let id = UUID()
        var day: LocalDay
    }

    struct StatisticsLink: Equatable {
        let id = UUID()
        var period: LinkedPeriodKind
        var day: LocalDay?
    }

    var tab: AppTab = .journal
    var paths: [AppTab: [Route]] = [:]
    var settings: SettingsRequest?
    var isCapturing = false
    /// The capture screen holds a photo that has not been saved.
    var captureHasDraft = false
    /// The edit screen was changed. Presenting the capture screen would close it without asking.
    var editorHasChanges = false
    var journalFocus: JournalFocus?
    var statisticsLink: StatisticsLink?
    /// Bumped after expenses, budgets or categories change so visible lists reload.
    private(set) var revision = 0
    @ObservationIgnored private var pending: NotificationRoute?

    func push(_ route: Route) { paths[tab, default: []].append(route) }
    func pop() { _ = paths[tab]?.popLast() }
    func openSettings(_ section: SettingsSection) { settings = SettingsRequest(section: section) }
    func capture() {
        settings = nil
        isCapturing = true
    }
    func dataChanged() { revision += 1 }

    func showJournal(day: LocalDay) {
        paths[.journal] = []
        journalFocus = JournalFocus(day: day)
        tab = .journal
    }

    func showStatistics(_ period: LinkedPeriodKind?, day: LocalDay? = nil) {
        paths[.statistics] = []
        if let period { statisticsLink = StatisticsLink(period: period, day: day) }
        tab = .statistics
    }

    /// Opens a notification's destination. Unsaved work stays on screen and goes first.
    func open(_ route: NotificationRoute) {
        if isCapturing, captureHasDraft {
            if route != .capture { pending = route }
            return
        }
        if editorHasChanges {
            pending = route
            return
        }
        switch route {
        case .capture: capture()
        case .statistics(let period, let day):
            isCapturing = false
            settings = nil
            showStatistics(period, day: day)
        case .expense(let id):
            isCapturing = false
            settings = nil
            push(.expense(id: id))
        }
    }

    func captureDidClose() {
        captureHasDraft = false
        openPending()
    }

    func editorDidClose() {
        editorHasChanges = false
        openPending()
    }

    private func openPending() {
        guard let route = pending else { return }
        pending = nil
        open(route)
    }

    func reset() {
        tab = .journal
        paths = [:]
        settings = nil
        isCapturing = false
        captureHasDraft = false
        editorHasChanges = false
        journalFocus = nil
        statisticsLink = nil
        pending = nil
    }
}

/// Destinations a push payload may open. Anything else is ignored, so a payload can never lead to
/// an arbitrary screen or URL.
enum NotificationRoute: Equatable {
    case capture
    case statistics(LinkedPeriodKind?, day: LocalDay?)
    case expense(id: String)

    static let reminderCategory = "journal-reminder"
    static let captureAction = "capture-now"

    init?(data: [AnyHashable: Any], action: String? = nil) {
        if action == Self.captureAction {
            self = .capture
            return
        }
        guard let value = data["route"] as? String, value.hasPrefix("/"), !value.hasPrefix("//"),
              let url = URLComponents(string: value)
        else { return nil }
        func query(_ name: String) -> String? { url.queryItems?.first { $0.name == name }?.value }
        func expense(_ id: String?) -> NotificationRoute? {
            guard let id, id.wholeMatch(of: /[1-9]\d{0,19}/) != nil else { return nil }
            return .expense(id: id)
        }
        switch url.path {
        case "/capture": self = .capture
        case "/statistics":
            guard let period = query("period").flatMap(LinkedPeriodKind.init) else {
                self = .statistics(nil, day: nil)
                return
            }
            self = .statistics(period, day: query("date").flatMap { LocalDay($0) })
        case "/expense":
            guard let route = expense(query("id")) else { return nil }
            self = route
        default:
            guard url.path.hasPrefix("/expense/"),
                  let route = expense(String(url.path.dropFirst("/expense/".count)))
            else { return nil }
            self = route
        }
    }
}
