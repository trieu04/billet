import Foundation

// Shapes of the Billet API, as the clients use them. They describe the contract, not the database.

struct User: Codable, Equatable, Identifiable {
    var id: String
    var username: String
    var email: String?
    var displayName: String
}

struct AuthResponse: Decodable {
    var accessToken: String
    var refreshToken: String?
    var user: User
    var requiresMfa: Bool?
}

struct Category: Codable, Hashable, Identifiable {
    var id: String
    var code: String?
    var name: String
    var color: String
    var icon: String
    var usageCount: Int
    var isCustom: Bool
}

struct Expense: Decodable, Hashable, Identifiable {
    var id: String
    var amountMinor: MinorAmount
    var currency: String
    var occurredAt: Date
    var categoryId: String
    var mediaAssetId: String?
    var caption: String?
    var merchant: String?
    var location: String?
    var version: Int

    var title: String { caption?.nonBlank ?? merchant?.nonBlank ?? "Khoản chi" }
}

struct ExpenseTotal: Decodable, Hashable {
    var currency: String
    var totalMinor: MinorAmount
    var count: Int
}

struct ExpenseList: Decodable {
    var data: [Expense]
    var nextCursor: String?
    var totals: [ExpenseTotal]
}

struct CalendarMonth: Decodable, Hashable, Identifiable {
    struct Day: Decodable, Hashable {
        var date: LocalDay
        var totalMinor: MinorAmount
        var count: Int
        var representativeMediaId: String?
        var mediaAssetIds: [String]?
    }

    var month: String
    var currency: String
    var totalMinor: MinorAmount
    var count: Int
    var days: [Day]
    var id: String { month }
}

struct CalendarHistory: Decodable { var months: [CalendarMonth] }

struct SpendingReport: Decodable, Equatable {
    struct Comparison: Decodable, Equatable {
        var from: Date
        var to: Date
        var totalMinor: MinorAmount
        var count: Int
        var changePercent: Double?
    }
    struct Bucket: Decodable, Equatable {
        var bucket: String
        var totalMinor: MinorAmount
        var count: Int
    }
    struct CategoryShare: Decodable, Equatable, Identifiable {
        var categoryId: String
        var name: String
        var totalMinor: MinorAmount
        var count: Int
        var sharePercent: Double?
        var id: String { categoryId }
    }
    struct Insight: Decodable, Equatable {
        var type: String
        var date: String?
        var amountMinor: MinorAmount?
    }

    var currency: String
    var totalMinor: MinorAmount
    var count: Int
    var comparison: Comparison
    var series: [Bucket]
    var categories: [CategoryShare]
    var insights: [Insight]
}

enum Appearance: String, Codable, CaseIterable, Identifiable {
    case system, light, dark
    var id: String { rawValue }
    var label: String {
        switch self {
        case .system: "Theo hệ thống"
        case .light: "Sáng"
        case .dark: "Tối"
        }
    }
}

struct Settings: Decodable, Equatable {
    var defaultCurrency: String
    var timezone: String
    var appearance: Appearance
    var reminderEnabled: Bool
    var reminderTime: String?
    var suggestionsEnabled: Bool
    var ruleLearningEnabled: Bool
    var suggestionLocationEnabled: Bool
    var budgetCycleStartDay: Int
    var budgetAlertsEnabled: Bool
    var introCompletedAt: Date?
    var checklistDismissedAt: Date?
    var summaryEnabled: Bool
    var notificationAmountsHidden: Bool
}

/// Only the fields that are set are sent. `reminderTime` can also be cleared, hence the double optional.
struct SettingsPatch: Encodable {
    var defaultCurrency: String?
    var timezone: String?
    var appearance: Appearance?
    var reminderEnabled: Bool?
    var reminderTime: String??
    var suggestionsEnabled: Bool?
    var ruleLearningEnabled: Bool?
    var suggestionLocationEnabled: Bool?
    var budgetCycleStartDay: Int?
    var budgetAlertsEnabled: Bool?
    var summaryEnabled: Bool?
    var notificationAmountsHidden: Bool?
    var introCompleted: Bool?
    var checklistDismissed: Bool?

    var affectsReminders: Bool { reminderEnabled != nil || reminderTime != nil || timezone != nil }
}

struct SettingsOptions: Decodable { var currencies: [String] }

struct Profile: Decodable, Equatable {
    var id: String
    var username: String
    var email: String?
    var displayName: String
    var expenseCount: Int
    var settings: Settings
}

struct BudgetCycle: Decodable, Equatable {
    var key: String
    var startDay: Int
    var startDate: LocalDay
    var endDate: LocalDay
}

struct BudgetToday: Decodable, Equatable {
    enum State: String, Decodable { case within, near, over }
    var date: LocalDay
    var daysLeft: Int
    var spentMinor: MinorAmount
    var spentBeforeTodayMinor: MinorAmount
    var allowanceMinor: MinorAmount?
    var overMinor: MinorAmount?
    var state: State?
}

struct BudgetCategoryLimit: Decodable, Equatable, Identifiable {
    var categoryId: String
    var limitMinor: MinorAmount
    var spentMinor: MinorAmount
    var remainingMinor: MinorAmount
    var id: String { categoryId }
}

struct Budget: Decodable, Equatable {
    var month: String
    var currency: String
    var isSet: Bool
    var limitMinor: MinorAmount?
    var spentMinor: MinorAmount
    var remainingMinor: MinorAmount?
    var cycle: BudgetCycle
    var today: BudgetToday?
    var categories: [BudgetCategoryLimit]?
}

struct ExportJob: Decodable, Identifiable, Equatable {
    enum Status: String, Decodable { case pending, processing, succeeded, failed, canceled }
    var id: String
    var status: Status
    var downloadExpiresAt: Date?
    var failureReason: String?
    var createdAt: Date

    var isRunning: Bool { status == .pending || status == .processing }
    func isDownloadable(now: Date = Date()) -> Bool {
        status == .succeeded && (downloadExpiresAt.map { $0 > now } ?? false)
    }
}

struct MediaReservation: Decodable {
    var id: String
    var uploadUrl: String
}
