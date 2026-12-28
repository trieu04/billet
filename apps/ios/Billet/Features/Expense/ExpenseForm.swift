import SwiftUI

enum ExpenseField: Hashable { case amount, caption, merchant, location, time }

/// A value one tap away.
struct FormOffer: Identifiable {
    let id: String
    let value: String
    var source: String?
    var symbol: String?
    let action: () -> Void
}

/// What the machine knows about the form: where values came from and what else it could be.
struct FormHints {
    var isPending = false
    var sources: [SuggestionField: String] = [:]
    var amount: [FormOffer] = []
    var merchant: [FormOffer] = []
    var category: [FormOffer] = []
    var time: [FormOffer] = []
}

/// The form for a new or saved expense: the photo with amount and caption on it, then category and
/// details. Each field's offers sit above the keyboard while it is edited.
struct ExpenseForm<Photo: View>: View {
    /// Digits, or major units for a currency with decimals.
    @Binding var amount: String
    var currency = "VND"
    @Binding var caption: String
    @Binding var merchant: String
    @Binding var time: Date
    let location: LocationField
    let categoryID: String?
    let onCategory: (String) -> Void
    var hints = FormHints()
    var error: String?
    let saving: String?
    let saveLabel: String
    var initialField: ExpenseField?
    /// True while a question covers the form; the keyboard would hide its buttons.
    var isCovered = false
    let onSave: () -> Void
    @ViewBuilder let photo: Photo

    @Environment(CategoryStore.self) private var categories
    @FocusState private var focus: ExpenseField?
    @State private var pickingTime = false

    private var isWhole: Bool { Money.fractionDigits(currency) == 0 }

    var body: some View {
        ScrollViewReader { proxy in
            ScrollView {
                VStack(spacing: 18) {
                    hero.id("hero")
                    categorySection
                    details
                    FormError(message: location.message).padding(.horizontal, Theme.gutter)
                }
                .padding(.top, 8)
                .padding(.bottom, 24)
            }
            .scrollDismissesKeyboard(.interactively)
            .onChange(of: focus) { _, field in
                guard let field else { return }
                withAnimation {
                    switch field {
                    case .amount, .caption: proxy.scrollTo("hero", anchor: .bottom)
                    default: proxy.scrollTo(field, anchor: .center)
                    }
                }
            }
        }
        .canvas()
        .disabled(saving != nil)
        .safeAreaInset(edge: .bottom, spacing: 0) { bottomBar }
        .task(id: isCovered) {
            guard !isCovered else {
                focus = nil
                return
            }
            // Focus set before the cover has settled is dropped.
            try? await Task.sleep(for: .milliseconds(350))
            guard !Task.isCancelled else { return }
            if initialField == .time { pickingTime = true } else { focus = initialField }
        }
        .onChange(of: error) { _, message in
            if message != nil, Money.majorToMinor(amount, currency: currency) == nil { focus = .amount }
        }
        .sheet(item: Binding(get: { location.primer }, set: { location.primer = $0 })) { primer in
            PermissionPrimer(
                permission: .location, denied: primer.denied, allow: location.allow,
                later: { location.primer = nil })
                .presentationDetents([.medium, .large])
                .presentationBackground(Theme.canvas)
        }
        .sheet(isPresented: $pickingTime) { timePicker }
    }

    // MARK: Photo, amount and caption

    private var hero: some View {
        photo
            .aspectRatio(3 / 4, contentMode: .fit)
            .overlay(alignment: .bottom) {
                LinearGradient(colors: [.clear, .black.opacity(0.72)], startPoint: .top, endPoint: .bottom)
                    .frame(height: 210)
                    .allowsHitTesting(false)
            }
            .overlay(alignment: .bottom) { heroFields }
            .clipShape(.rect(cornerRadius: 30, style: .continuous))
            // Short enough that amount, caption and category fit above the keyboard.
            .frame(maxHeight: 400)
            .padding(.horizontal, Theme.gutter)
    }

    private var heroFields: some View {
        VStack(alignment: .leading, spacing: 6) {
            if hints.isPending {
                HStack(spacing: 8) {
                    ProgressView().controlSize(.small).tint(.white)
                    Text("Đang đọc ảnh…")
                }
                .font(.footnote.weight(.medium))
                .padding(.horizontal, 12).frame(minHeight: 32)
                .background(.black.opacity(0.4), in: .capsule)
                .accessibilityElement(children: .combine)
            } else if let source = hints.sources[.amountMinor] {
                SourceBadge(label: "Số tiền · \(source)")
            }
            HStack(alignment: .firstTextBaseline, spacing: 4) {
                TextField(
                    "Số tiền", text: Binding(
                        get: { isWhole ? AmountInput.grouped(amount) : amount },
                        set: { amount = isWhole ? AmountInput.digits($0) : $0 }),
                    prompt: Text("0").foregroundStyle(.white.opacity(0.7)))
                    .keyboardType(isWhole ? .numberPad : .decimalPad)
                    .focused($focus, equals: .amount)
                    .font(.amount(.largeTitle))
                    .minimumScaleFactor(0.6)
                    .fixedSize(horizontal: false, vertical: true)
                    .accessibilityLabel("Số tiền")
                    .accessibilityIdentifier("amount")
                Text(currency == "VND" ? "₫" : currency).font(.amount(.title2)).opacity(0.8).accessibilityHidden(true)
            }
            TextField(
                "", text: $caption.limited(500),
                prompt: Text(merchant.nonBlank ?? "Thêm tiêu đề").foregroundStyle(.white.opacity(0.7)))
                .focused($focus, equals: .caption)
                .submitLabel(.done)
                .font(.headline)
                .frame(minHeight: 32)
                .accessibilityLabel("Tiêu đề")
                .accessibilityIdentifier("caption")
        }
        .foregroundStyle(.white)
        .tint(.white)
        .shadow(color: .black.opacity(0.35), radius: 6, y: 1)
        .padding(18)
    }

    // MARK: Category

    private var categorySection: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("Danh mục").font(.headline).accessibilityAddTraits(.isHeader)
                Spacer()
                if let source = hints.sources[.categoryId] { SourceBadge(label: source) }
            }
            .padding(.horizontal, Theme.gutter)
            CategoryPicker(selectedID: categoryID, onSelect: onCategory)
            if let offer = hints.category.first {
                OfferChip(offer: offer, field: "Danh mục").padding(.horizontal, Theme.gutter)
            }
            if categories.loader.error != nil, categories.all.isEmpty {
                Button("Chưa tải được danh mục · Thử lại") { Task { await categories.refresh() } }
                    .font(.subheadline).tint(Theme.link).frame(minHeight: 44).padding(.horizontal, Theme.gutter)
            }
        }
    }

    // MARK: Details

    private var details: some View {
        VStack(spacing: 0) {
            row(.merchant, "Cửa hàng", "bag", source: hints.sources[.merchant],
                offer: focus == .merchant ? nil : hints.merchant.first) {
                TextField("Thêm cửa hàng", text: $merchant.limited(160))
                    .focused($focus, equals: .merchant)
                    .submitLabel(.done)
                    .accessibilityLabel("Tên cửa hàng")
                    .accessibilityIdentifier("merchant")
            }
            Divider().padding(.leading, 56)
            row(.location, "Địa điểm", "mappin.and.ellipse") {
                HStack {
                    TextField("Thêm địa điểm", text: Binding(get: { location.text }, set: location.type))
                        .focused($focus, equals: .location)
                        .submitLabel(.done)
                        .accessibilityLabel("Địa điểm")
                        .accessibilityIdentifier("location")
                    Button(action: location.fillCurrentPlace) {
                        Group {
                            if location.isLocating { ProgressView() } else { Image(systemName: "location.fill") }
                        }
                        .frame(width: 44, height: 44)
                        .background(Theme.chip, in: .circle)
                    }
                    .tint(Theme.link)
                    .disabled(location.isLocating)
                    .accessibilityLabel("Dùng vị trí hiện tại")
                }
            }
            Divider().padding(.leading, 56)
            row(.time, "Thời gian", "clock", source: hints.sources[.occurredAt],
                offer: hints.time.first { $0.source != nil }) {
                Button {
                    focus = nil
                    pickingTime = true
                } label: {
                    HStack {
                        Text(DateText.timestamp(time)).foregroundStyle(Theme.text)
                        Spacer()
                        Image(systemName: "chevron.right").font(.footnote.weight(.semibold))
                            .foregroundStyle(Theme.secondary)
                    }
                    .frame(minHeight: 32)
                    .contentShape(.rect)
                }
                .accessibilityLabel("Thời gian chi tiêu, \(DateText.timestamp(time))")
            }
        }
        .background(Theme.card, in: .rect(cornerRadius: Theme.radius, style: .continuous))
        .padding(.horizontal, Theme.gutter)
    }

    private func row(
        _ field: ExpenseField, _ label: String, _ symbol: String, source: String? = nil, offer: FormOffer? = nil,
        @ViewBuilder content: () -> some View
    ) -> some View {
        HStack(alignment: .top, spacing: 14) {
            Image(systemName: symbol).font(.body.weight(.medium)).foregroundStyle(Theme.link)
                .frame(width: 28, height: 28)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 4) {
                HStack {
                    Text(label).font(.caption.weight(.medium)).foregroundStyle(Theme.secondary)
                    if let source { SourceBadge(label: source) }
                }
                .accessibilityHidden(source == nil)
                content()
                if let offer { OfferChip(offer: offer, field: label).padding(.top, 4) }
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 12)
        .id(field)
    }

    private var timePicker: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 14) {
                    DatePicker("Thời gian chi tiêu", selection: $time)
                        .datePickerStyle(.graphical)
                        .tint(Theme.coral)
                        .environment(\.locale, Money.vietnamese)
                    FlowLayout {
                        ForEach(hints.time) { OfferChip(offer: $0, field: "Thời gian") }
                    }
                }
                .padding(.horizontal, 20)
            }
            .navigationTitle("Thời gian")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) { Button("Xong") { pickingTime = false } }
            }
        }
        .presentationDetents([.large])
        .presentationBackground(Theme.canvas)
    }

    // MARK: Bottom bar

    private var offers: [FormOffer] {
        switch focus {
        case .amount: hints.amount
        case .merchant: hints.merchant
        case .caption:
            merchant.nonBlank.flatMap { $0 == caption.trimmed ? nil : $0 }.map { name in
                [FormOffer(id: "caption", value: name) { caption = name }]
            } ?? hints.merchant.map { offer in
                FormOffer(id: "caption-\(offer.id)", value: offer.value) { caption = offer.value }
            }
        case .location:
            [FormOffer(id: "here", value: "Vị trí hiện tại", symbol: "location.fill", action: location.fillCurrentPlace)]
        case .time, nil: []
        }
    }

    private var bottomBar: some View {
        VStack(spacing: 10) {
            FormError(message: error)
            if focus != nil {
                HStack(spacing: 10) {
                    ScrollView(.horizontal) {
                        HStack(spacing: 8) { ForEach(offers) { OfferChip(offer: $0, field: nil) } }
                    }
                    .scrollIndicators(.hidden)
                    Button("Xong") { focus = nil }
                        .font(.subheadline.weight(.semibold)).tint(Theme.link)
                        .frame(minWidth: 44, minHeight: 44)
                        .accessibilityLabel("Đóng bàn phím")
                    Button(saveLabelShort, action: save)
                        .buttonStyle(.primary(busy: saving != nil, fullWidth: false))
                        .accessibilityLabel(saveLabel)
                        .accessibilityIdentifier("save-expense")
                }
            } else {
                Button(action: save) { Text(saveLabel) }
                    .buttonStyle(.primary(busy: saving != nil))
                    .accessibilityIdentifier("save-expense")
                if let saving { Text(saving).font(.footnote).foregroundStyle(Theme.secondary) }
            }
        }
        .padding(.horizontal, Theme.gutter)
        .padding(.vertical, 10)
        .background(.bar)
        .animation(.snappy(duration: 0.2), value: focus == nil)
    }

    private var saveLabelShort: String { "Lưu" }

    private func save() {
        focus = nil
        onSave()
    }
}

/// Says where a value came from.
struct SourceBadge: View {
    let label: String

    var body: some View {
        Label(label, systemImage: "sparkles")
            .font(.caption.weight(.semibold))
            .lineLimit(1)
            .foregroundStyle(Theme.text)
            .padding(.horizontal, 9).padding(.vertical, 4)
            .background(Theme.lavender, in: .capsule)
            .shadow(color: .clear, radius: 0)
    }
}

struct OfferChip: View {
    let offer: FormOffer
    let field: String?

    var body: some View {
        Button {
            offer.action()
            Haptics.select()
        } label: {
            HStack(spacing: 6) {
                Image(systemName: offer.symbol ?? "sparkles").font(.caption.weight(.semibold)).foregroundStyle(Theme.link)
                Text(offer.value).font(.subheadline.weight(.semibold)).foregroundStyle(Theme.text)
                if let source = offer.source { Text(source).font(.caption).foregroundStyle(Theme.secondary) }
            }
            .lineLimit(1)
            .padding(.horizontal, 12)
            .frame(minHeight: 40)
            .background(Theme.lavender.opacity(0.7), in: .capsule)
        }
        .buttonStyle(.press)
        .accessibilityLabel(["Dùng", field, offer.value, offer.source].compactMap { $0 }.joined(separator: " "))
    }
}

extension Binding where Value == String {
    /// Cuts typed or pasted text at the length the server accepts.
    func limited(_ length: Int) -> Binding<String> {
        Binding(get: { wrappedValue }, set: { wrappedValue = String($0.prefix(length)) })
    }
}
