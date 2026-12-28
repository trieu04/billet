import SwiftUI

/// Turns a photo into an expense. The photo is read in the background while the user types.
struct CaptureReviewScreen: View {
    let photo: CapturedPhoto

    @Environment(\.apiClient) private var api
    @Environment(CaptureFlow.self) private var flow
    @Environment(CategoryStore.self) private var categories
    @Environment(ShareArrivals.self) private var arrivals
    @Environment(SuggestionEngine.self) private var suggestions
    @State private var caption = ""
    @State private var location = LocationField()
    @State private var image: UIImage?
    @State private var stage: String?
    @State private var error: String?
    @State private var confirmingClose = false
    @State private var uploadedID: String?
    @State private var attempt = SaveAttempt<Fingerprint, CreateExpense>()
    /// A machine amount leaves the draft when the user types over it; it stays on offer.
    @State private var machineAmount: (value: String, label: String?)?

    private struct Fingerprint: Hashable {
        var amount: Int64
        var caption, merchant, location, category: String?
        var latitude, longitude: String?
        var occurredAt: Date
    }

    private var session: SuggestionSession { photo.suggestions }
    private var draft: SuggestionDraft { session.draft }

    var body: some View {
        NavigationStack {
            ExpenseForm(
                amount: value(.amountMinor), caption: $caption, merchant: value(.merchant), time: time,
                location: location, categoryID: categoryID, onCategory: { session.edit(.categoryId, $0) },
                hints: hints, error: error, saving: stage, saveLabel: "Lưu chi tiêu",
                initialField: .amount, isCovered: session.question != nil, onSave: save
            ) {
                ZStack {
                    Theme.peach
                    if let image {
                        Color.clear.overlay { Image(uiImage: image).resizable().scaledToFill() }.clipped()
                    }
                }
                .accessibilityElement()
                .accessibilityLabel(photo.sampleCategoryCode == nil ? "Ảnh vừa chụp" : "Ảnh mẫu")
            }
            .navigationTitle("Khoản chi mới")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button { confirmingClose = true } label: { Image(systemName: "xmark") }
                        .accessibilityLabel("Tùy chọn thoát")
                        .disabled(stage != nil)
                        .confirmationDialog(
                            "Bỏ khoản chi này?", isPresented: $confirmingClose, titleVisibility: .visible
                        ) {
                            Button("Bỏ và chụp lại") { flow.discardPhoto() }
                            Button("Bỏ và về Nhật ký", role: .destructive) { flow.close() }
                            Button("Ở lại", role: .cancel) {}
                        } message: {
                            Text("Ảnh và nội dung chưa lưu sẽ bị bỏ.")
                        }
                }
            }
        }
        .task {
            image = await MediaStore.decode(photo.url, maxPixel: 1600)
            // The photo shows first; reading it must not delay the screen.
            session.start()
        }
        .task { if categories.all.isEmpty { await categories.refresh() } }
        .onChange(of: draftState, initial: true) { _, state in flow.draft = state }
        .onChange(of: draft.values[.amountMinor]) { _, _ in
            error = nil
            rememberMachineAmount()
        }
        .sheet(item: Binding(get: { session.question }, set: { _ in })) { question in
            PhotoConsentSheet(question: question) { suggestions.answer(question, $0) }
        }
        .alert("Thay bằng ảnh vừa chia sẻ?", isPresented: Binding(
            get: { arrivals.waiting != nil && draftState == .dirty }, set: { _ in })
        ) {
            Button("Giữ bản đang sửa", role: .cancel) {
                if let image = arrivals.waiting { arrivals.complete(id: image.id) }
            }
            Button("Thay ảnh", role: .destructive) {
                if let image = arrivals.waiting { flow.review(shared: image) }
            }
        } message: {
            Text("Nội dung đang sửa sẽ bị bỏ.")
        }
    }

    private var draftState: DraftState {
        if stage != nil { return .saving }
        return draft.isLocked || caption.nonBlank != nil || location.text.nonBlank != nil ? .dirty : .clean
    }

    // MARK: Values

    private func value(_ field: SuggestionField) -> Binding<String> {
        Binding(get: { draft.values[field] ?? "" }, set: { new in
            // Text fields also write when nothing changed, which is not an edit.
            if new != draft.values[field] ?? "" { session.edit(field, new) }
        })
    }

    private var time: Binding<Date> {
        Binding(
            get: { draft.values[.occurredAt].flatMap(ISODate.parse) ?? photo.capturedAt },
            set: { session.edit(.occurredAt, ISODate.string($0)) })
    }

    /// A suggested category only counts when the account still has it.
    private var draftCategory: String? { categories[draft.values[.categoryId]]?.id }

    private var categoryID: String? {
        draftCategory
            ?? categories.all.first { $0.code != nil && $0.code == photo.sampleCategoryCode }?.id
            ?? categories.all.first?.id
    }

    // MARK: Hints

    private var hints: FormHints {
        var hints = FormHints(isPending: session.isPending)
        for field in SuggestionField.allCases { hints.sources[field] = session.sourceLabel(field) }
        if draftCategory == nil { hints.sources[.categoryId] = nil }
        hints.amount = amountOffers
        hints.merchant = offers(.merchant) { $0 }
        hints.category = offers(.categoryId) { categories[$0]?.name }
        hints.time = timeOffers
        return hints
    }

    private func offers(_ field: SuggestionField, _ text: (String) -> String?) -> [FormOffer] {
        (draft.suggestions[field] ?? []).compactMap { item in
            text(item.value).map { value in
                FormOffer(id: item.id, value: value, source: session.label(item)) {
                    session.apply(field, id: item.id)
                }
            }
        }
    }

    private var amountOffers: [FormOffer] {
        let pending = draft.suggestions[.amountMinor] ?? []
        let machine = pending.map(\.value) + [machineAmount?.value].compactMap { $0 }
        return AmountInput.suggestions(typed: draft.values[.amountMinor] ?? "", machine: machine).compactMap { value in
            guard let amount = MinorAmount(text: value) else { return nil }
            let offer = pending.first { $0.value == value }
            let label = offer.map(session.label) ?? (machineAmount?.value == value ? machineAmount?.label : nil)
            return FormOffer(id: value, value: Money.format(amount), source: label) {
                if let offer { session.apply(.amountMinor, id: offer.id) } else { session.edit(.amountMinor, value) }
            }
        }
    }

    private var timeOffers: [FormOffer] {
        var result = offers(.occurredAt) { ISODate.parse($0).map(DateText.full) }
        let captured = DateText.full(photo.capturedAt)
        if captured != DateText.full(time.wrappedValue), !result.contains(where: { $0.value == captured }) {
            result.append(FormOffer(
                id: "captured", value: captured,
                source: photo.sharedID == nil ? "Giờ chụp ảnh" : "Giờ nhận ảnh", symbol: "camera"
            ) { session.edit(.occurredAt, draft.captureTime) })
        }
        result.append(FormOffer(id: "now", value: "Bây giờ", symbol: "clock") {
            session.edit(.occurredAt, ISODate.string(Date()))
        })
        return result
    }

    private func rememberMachineAmount() {
        guard draft.machineProvenance(.amountMinor) != nil, let value = draft.values[.amountMinor] else { return }
        machineAmount = (value, session.sourceLabel(.amountMinor))
    }

    // MARK: Saving

    private func save() {
        guard stage == nil else { return }
        guard let amount = AmountInput.amount(draft.values[.amountMinor] ?? "") else {
            error = "Nhập số tiền lớn hơn 0, chỉ gồm các chữ số."
            return
        }
        error = nil
        let category = categoryID
        let content = Fingerprint(
            amount: amount.value, caption: caption.nonBlank, merchant: draft.values[.merchant]?.nonBlank,
            location: location.text.nonBlank, category: category, latitude: location.place?.latitude,
            longitude: location.place?.longitude, occurredAt: time.wrappedValue)
        var body = attempt.body(for: content) { key in
            var body = CreateExpense(
                amountMinor: amount, occurredAt: content.occurredAt, categoryId: category, caption: content.caption,
                merchant: content.merchant, location: content.location, latitude: content.latitude,
                longitude: content.longitude, idempotencyKey: key)
            if let extra = session.savePayload {
                body.inferenceId = extra.inferenceId
                body.imageType = extra.imageType
                body.personalChoiceId = extra.personalChoiceId
                body.placeKey = extra.placeKey
                body.merchantKey = extra.merchantKey
                body.fieldProvenance = extra.fieldProvenance
                // The fallback category was nobody's suggestion.
                if category != draft.values[.categoryId] { body.fieldProvenance?["categoryId"] = nil }
            }
            return body
        }
        stage = "Đang tải ảnh…"
        Task {
            do {
                if uploadedID == nil { uploadedID = try await api.uploadPhoto(photo.url) }
                body.mediaAssetId = uploadedID
                stage = "Đang lưu chi tiêu…"
                let expense = try await api.createExpense(body)
                Haptics.success()
                AccessibilityNotification.Announcement("Đã lưu chi tiêu vào dòng thời gian").post()
                flow.didSave(expense)
            } catch {
                Haptics.warning()
                self.error = error.userMessage("Không thể lưu. Hãy thử lại.")
                stage = nil
            }
        }
    }
}
