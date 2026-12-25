import Foundation
import Observation

/// The account's categories, shared by every screen that names or picks one.
@MainActor @Observable
final class CategoryStore {
    let loader = Loader<[Category]>()
    @ObservationIgnored private let api: APIClient

    init(api: APIClient) { self.api = api }

    var all: [Category] { loader.value ?? [] }
    subscript(_ id: String?) -> Category? { all.first { $0.id == id } }

    func refresh() async { await loader.load { try await api.send(.get, "/categories") } }

    struct Draft: Encodable { var name: String; var color: String; var icon: String }

    @discardableResult
    func save(_ draft: Draft, id: String?) async throws -> Category {
        let saved: Category = try await api.send(
            id == nil ? .post : .patch, id.map { "/categories/\($0)" } ?? "/categories", body: .json(draft))
        if let index = all.firstIndex(where: { $0.id == saved.id }) {
            loader.value?[index] = saved
        } else {
            loader.value = all + [saved]
        }
        return saved
    }

    func delete(_ id: String) async throws {
        try await api.perform(.delete, "/categories/\(id)")
        loader.value?.removeAll { $0.id == id }
    }

    func clear() { loader.reset() }
}
