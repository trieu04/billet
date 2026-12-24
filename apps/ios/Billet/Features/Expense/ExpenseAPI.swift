import Foundation

struct CreateExpense: Encodable {
    var amountMinor: MinorAmount
    var currency = "VND"
    var occurredAt: Date
    var occurredTimezone = TimeZone.current.identifier
    var categoryId: String?
    var mediaAssetId: String?
    var caption: String?
    var merchant: String?
    var location: String?
    var latitude: String?
    var longitude: String?
    var inferenceId: String?
    var imageType: String?
    var personalChoiceId: String?
    var placeKey: String?
    var merchantKey: String?
    var fieldProvenance: [String: FieldProvenance]?
    var idempotencyKey: String
}

/// Emptied texts are sent as `null`. The time and place are only sent when they changed.
struct UpdateExpense: Encodable {
    struct Location { var text: String?; var latitude: String?; var longitude: String? }

    var version: Int
    var amountMinor: MinorAmount
    var categoryId: String
    var caption: String?
    var merchant: String?
    var occurredAt: Date?
    var location: Location?

    private enum Key: CodingKey {
        case version, amountMinor, categoryId, caption, merchant, occurredAt, location, latitude, longitude
    }

    func encode(to encoder: Encoder) throws {
        var values = encoder.container(keyedBy: Key.self)
        try values.encode(version, forKey: .version)
        try values.encode(amountMinor, forKey: .amountMinor)
        try values.encode(categoryId, forKey: .categoryId)
        try values.encode(caption, forKey: .caption)
        try values.encode(merchant, forKey: .merchant)
        try values.encodeIfPresent(occurredAt, forKey: .occurredAt)
        if let location {
            try values.encode(location.text, forKey: .location)
            try values.encode(location.latitude, forKey: .latitude)
            try values.encode(location.longitude, forKey: .longitude)
        }
    }
}

extension APIClient {
    func expense(_ id: String) async throws -> Expense { try await send(.get, "/expenses/\(id)") }
    func createExpense(_ body: CreateExpense) async throws -> Expense {
        try await send(.post, "/expenses", body: .json(body))
    }
    func updateExpense(_ id: String, _ body: UpdateExpense) async throws -> Expense {
        try await send(.patch, "/expenses/\(id)", body: .json(body))
    }
    func deleteExpense(_ id: String) async throws { try await perform(.delete, "/expenses/\(id)") }

    /// Reserves a media asset and uploads the JPEG to it.
    func uploadPhoto(_ file: URL) async throws -> String {
        struct Reservation: Encodable { let mimeType: String; let sizeBytes: Int }
        guard let size = try? file.resourceValues(forKeys: [.fileSizeKey]).fileSize, size > 0 else {
            throw UserFacingError("Không đọc được ảnh. Hãy chọn hoặc chụp lại.")
        }
        let media: MediaReservation = try await send(
            .post, "/media", body: .json(Reservation(mimeType: "image/jpeg", sizeBytes: size)))
        try await perform(.put, media.uploadUrl, body: .file(file, contentType: "image/jpeg"))
        return media.id
    }
}
