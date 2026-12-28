import FirebaseCore
import FirebaseMessaging
import SwiftUI
import UIKit
import UserNotifications

/// Push permission and device registration. Without a bundled Firebase configuration push is
/// unavailable and nothing here runs.
@MainActor @Observable
final class PushNotifications: NSObject {
    enum Permission { case granted, denied, undetermined, unavailable }

    private(set) var permission: Permission = .unavailable
    @ObservationIgnored var onOpen: ((NotificationRoute) -> Void)?
    @ObservationIgnored private let api: APIClient
    @ObservationIgnored private var isActive = false
    @ObservationIgnored private var token: String?
    @ObservationIgnored private var registered: String?
    @ObservationIgnored private var isSignedIn = false

    init(api: APIClient) { self.api = api }

    /// Must run before the app finishes launching, or the tap that launched the app is lost.
    func configure() {
        let center = UNUserNotificationCenter.current()
        center.delegate = self
        center.setNotificationCategories([UNNotificationCategory(
            identifier: NotificationRoute.reminderCategory,
            actions: [UNNotificationAction(
                identifier: NotificationRoute.captureAction, title: "Chụp ngay", options: .foreground)],
            intentIdentifiers: [])])
        guard Bundle.main.url(forResource: "GoogleService-Info", withExtension: "plist") != nil else { return }
        FirebaseApp.configure()
        Messaging.messaging().delegate = self
        isActive = true
        permission = .undetermined
    }

    func didRegister(_ deviceToken: Data) { if isActive { Messaging.messaging().apnsToken = deviceToken } }

    /// Reads the permission again; it may have changed in the system settings.
    func refresh() async {
        guard isActive else { return }
        permission = await currentPermission()
        if permission == .granted {
            UIApplication.shared.registerForRemoteNotifications()
            await register()
        }
    }

    func signedIn() async {
        isSignedIn = true
        await refresh()
    }

    /// Asks at a moment the user chose, such as turning on reminders.
    func request() async -> Permission {
        guard isActive else { return .unavailable }
        if await currentPermission() == .undetermined {
            _ = try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge])
        }
        await refresh()
        return permission
    }

    /// Needs the session, so it runs before signing out. An earlier launch may have registered the
    /// device, so the token counts even when this one has not.
    func unregister() async {
        isSignedIn = false
        guard isActive, let value = registered ?? token ?? Messaging.messaging().fcmToken else { return }
        registered = nil
        try? await api.perform(.delete, "/notifications/devices", body: .json(["token": value]))
    }

    /// Every way out ends here, also a session the server ended. The next account registers again.
    func signedOut() {
        isSignedIn = false
        registered = nil
    }

    private func currentPermission() async -> Permission {
        switch await UNUserNotificationCenter.current().notificationSettings().authorizationStatus {
        case .authorized, .provisional, .ephemeral: .granted
        case .denied: .denied
        default: .undetermined
        }
    }

    private func register() async {
        guard isSignedIn, permission == .granted, let token, token != registered else { return }
        do {
            try await api.perform(.post, "/notifications/devices", body: .json(["token": token, "platform": "ios"]))
            registered = token
        } catch {
            // Tried again on the next activation.
        }
    }
}

extension PushNotifications: MessagingDelegate {
    nonisolated func messaging(_ messaging: Messaging, didReceiveRegistrationToken fcmToken: String?) {
        Task { @MainActor in
            token = fcmToken
            await register()
        }
    }
}

extension PushNotifications: UNUserNotificationCenterDelegate {
    nonisolated func userNotificationCenter(
        _ center: UNUserNotificationCenter, willPresent notification: UNNotification
    ) async -> UNNotificationPresentationOptions { [.banner, .list] }

    nonisolated func userNotificationCenter(
        _ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse
    ) async {
        let route = NotificationRoute(
            data: response.notification.request.content.userInfo, action: response.actionIdentifier)
        guard let route else { return }
        await MainActor.run { onOpen?(route) }
    }
}
