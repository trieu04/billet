import CoreLocation
import Foundation

struct Place: Equatable {
    var label: String
    var latitude: String
    var longitude: String
}

/// Reads the current position once. Only `requestPermission` can show the system prompt.
@MainActor
final class PlaceReader: NSObject, CLLocationManagerDelegate {
    enum Permission { case granted, undetermined, denied }

    private let manager = CLLocationManager()
    private var authorization: CheckedContinuation<Void, Never>?
    private var position: CheckedContinuation<CLLocation?, Never>?

    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyHundredMeters
    }

    var permission: Permission {
        switch manager.authorizationStatus {
        case .authorizedAlways, .authorizedWhenInUse: .granted
        case .notDetermined: .undetermined
        default: .denied
        }
    }

    func requestPermission() async -> Permission {
        guard permission == .undetermined, authorization == nil else { return permission }
        await withCheckedContinuation {
            authorization = $0
            manager.requestWhenInUseAuthorization()
        }
        return permission
    }

    func location() async -> CLLocation? {
        guard permission == .granted, position == nil else { return nil }
        return await withCheckedContinuation {
            position = $0
            manager.requestLocation()
        }
    }

    /// The position with a short address, or the coordinates when the address is unknown.
    func currentPlace() async -> Place? {
        guard let location = await location() else { return nil }
        func text(_ value: Double) -> String {
            String(format: "%.6f", locale: Locale(identifier: "en_US_POSIX"), value)
        }
        let latitude = text(location.coordinate.latitude)
        let longitude = text(location.coordinate.longitude)
        let mark = try? await CLGeocoder().reverseGeocodeLocation(location).first
        let label = PlaceLabel.join([
            mark?.name, mark?.thoroughfare, mark?.subLocality ?? mark?.subAdministrativeArea,
            mark?.locality ?? mark?.administrativeArea,
        ])
        return Place(label: label ?? "\(latitude), \(longitude)", latitude: latitude, longitude: longitude)
    }

    /// Coarse area (about 150 m) for suggestions. Never asks for permission.
    static func existingPlaceKey() async -> String? {
        let reader = PlaceReader()
        guard reader.permission == .granted else { return nil }
        var location = reader.manager.location.flatMap {
            $0.timestamp.timeIntervalSinceNow > -300 && (0...300).contains($0.horizontalAccuracy) ? $0 : nil
        }
        if location == nil { location = await reader.location() }
        return location.flatMap {
            SuggestionKeys.geohash(latitude: $0.coordinate.latitude, longitude: $0.coordinate.longitude)
        }
    }

    nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        MainActor.assumeIsolated {
            // Also called once right after the delegate is set, before the user answered.
            guard permission != .undetermined else { return }
            authorization?.resume()
            authorization = nil
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        MainActor.assumeIsolated { finish(locations.last) }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        MainActor.assumeIsolated { finish(nil) }
    }

    private func finish(_ location: CLLocation?) {
        position?.resume(returning: location)
        position = nil
    }
}

enum PlaceLabel {
    /// Address parts joined by commas, leaving out those that repeat an earlier one.
    static func join(_ parts: [String?]) -> String? {
        var kept: [String] = []
        for part in parts.compactMap({ $0?.nonBlank })
        where !kept.contains(where: { $0.lowercased().contains(part.lowercased()) }) {
            kept.append(part)
        }
        return String(kept.joined(separator: ", ").prefix(240)).nonBlank
    }
}
