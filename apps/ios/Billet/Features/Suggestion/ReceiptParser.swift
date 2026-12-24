import CoreGraphics
import Foundation

struct OCRLine: Equatable {
    var text: String
    /// Position on the photo, top-left origin. Any unit works; only relations matter.
    var box: CGRect?
}

/// Reads total, date and merchant from the text of a Vietnamese receipt.
///
/// OCR drops diacritics and misreads `đ`, so keywords are matched against plain lowercase text and
/// amounts are recognised by digits and separators rather than by the currency sign.
struct ReceiptParser {
    struct Amount: Equatable { var value: Int64; var confidence: Double; var line: Int }
    struct Moment: Equatable { var value: Date; var confidence: Double; var line: Int; var hasTime: Bool }
    struct Merchant: Equatable { var value: String; var confidence: Double; var line: Int }

    let amounts: [Amount]
    let dates: [Moment]
    let merchants: [Merchant]

    /// - Parameters:
    ///   - captureTime: used for a receipt dated the same day but without a time.
    ///   - utcOffset: minutes east of UTC that receipt dates are written in; Vietnam by default.
    init(_ lines: [OCRLine], captureTime: Date? = nil, utcOffset: Int = 7 * 60) {
        let plain = lines.map { SuggestionKeys.plain($0.text) }
        amounts = Self.amounts(lines, plain)
        dates = Self.dates(plain, captureTime: captureTime, offset: TimeInterval(utcOffset * 60))
        merchants = Self.merchants(lines, plain)
    }

    /// The best value per field, ready to merge.
    func candidates(generation: Int) -> [SuggestionCandidate] {
        func make(_ field: SuggestionField, _ value: String, _ confidence: Double) -> SuggestionCandidate {
            SuggestionCandidate(id: "ocr:\(field.rawValue)", generation: generation, field: field,
                                value: value, source: .ocr, confidence: confidence)
        }
        return [
            amounts.first.map { make(.amountMinor, String($0.value), $0.confidence) },
            dates.first.map { make(.occurredAt, ISODate.string($0.value), $0.confidence) },
            merchants.first.map { make(.merchant, $0.value, $0.confidence) },
        ].compactMap { $0 }
    }

    private static func clamp(_ value: Double, _ low: Double, _ high: Double) -> Double {
        min(high, max(low, value))
    }
}

// MARK: - Amounts

private extension ReceiptParser {
    enum LineKind { case excluded, labelled(Double), other }

    struct Token { var value: Int64; var hasSeparator: Bool; var hasCurrency: Bool }

    static let cash = Pattern(#"\b(?:tien mat|tien khach dua|khach dua|khach tra|tien thua|tien thoi|thoi lai|tra lai|tien tra lai|cash|change|tien tip)\b"#)
    static let contact = Pattern(#"\b(?:dt|tel|sdt|hotline|phone|fax|zalo|mst|ma so thue|tax code|stk|so tai khoan|ma giao dich|transaction id|so du|balance(?! due)|dia chi|dc|ma don|ma hd|so hd|so hoa don|bill no|order no|bien so|so ve|ma ve)\b"#)
    // Identifiers only at the start of a line: “Thanh toán từ tài khoản” is a total.
    static let account = Pattern(#"^\W*(?:tai khoan|reference)\b"#)
    static let taxOrDiscount = Pattern(#"\b(?:vat|thue|gtgt|giam gia|chiet khau|khuyen mai|discount|phi dich vu|phi phuc vu|service charge|voucher|diem tich luy|tich diem|points?)\b"#)
    static let subtotal = Pattern(#"\b(?:tam tinh|tong tien hang|tong hang|cong tien hang|tien hang|subtotal|sub total|tong tam|truoc thue|truoc giam gia)\b"#)
    /// Most specific wording first.
    static let totals: [(Pattern, Double)] = [
        (Pattern(#"\b(?:tong cong thanh toan|tong tien thanh toan|tong thanh toan|so tien thanh toan|so tien giao dich|so tien chuyen|tien thanh toan|can thanh toan|phai thanh toan|grand total|amount due|total due|balance due)\b"#), 0.95),
        (Pattern(#"\bthanh toan\b"#), 0.92),
        (Pattern(#"\b(?:tong cong|tong tien|tong so tien|tong bill|tong don|total)\b"#), 0.9),
        (Pattern(#"\bthanh tien\b"#), 0.7),
    ]
    // “(đã gồm VAT 8%)” after a total must not turn it into a tax line.
    static let notes = [Pattern(#"\([^)]*\)"#), Pattern(#"\b(?:da|bao)\s+gom\b.*$"#), Pattern(#"\bincl\w*\b.*$"#)]

    static let currencySuffix = Pattern(#"^\s*(?:vnd|dong|d|₫)(?![a-z])"#)
    static let amountOnly = Pattern(#"^[\s:]*\d[\d.,]*\s*(?:vnd|dong|d|₫)?\s*$"#)
    static let number = Pattern(#"\d[\d.,]*"#)
    static let grouped = Pattern(#"^(\d{1,3})((?:[.,]\d{3})+)(?:[.,]\d{1,2})?$"#)
    static let percent = Pattern(#"\d[\d.,]*\s*%"#)

    static func classify(_ line: String) -> LineKind {
        let core = notes.reduce(line) { $1.replace(in: $0) { _ in " " } }
        if contact.matches(core) || account.matches(core) || cash.matches(core) { return .excluded }
        if subtotal.matches(core) { return .labelled(0.45) }
        if taxOrDiscount.matches(core) { return .excluded }
        return totals.first { $0.0.matches(core) }.map { .labelled($0.1) } ?? .other
    }

    /// Blanks out dates, times and percentages, keeping every other character in place.
    static func mask(_ line: String) -> String {
        [numericDate, isoDate, clock, percent].reduce(line) { text, pattern in
            pattern.replace(in: text) { String(repeating: " ", count: $0.utf16.count) }
        }
    }

    static func tokens(_ line: String, allowBareDigits: Bool) -> [Token] {
        let masked = mask(line)
        return number.all(in: masked).compactMap { match in
            var raw = match[0]
            while raw.hasSuffix(".") || raw.hasSuffix(",") { raw.removeLast() }
            guard !raw.hasPrefix("0") else { return nil }
            let rest = String(masked.utf16.dropFirst(match.end)) ?? ""
            let hasCurrency = currencySuffix.matches(rest)
            let value: Int64?
            let hasSeparator: Bool
            if let parts = grouped.first(in: raw) {
                value = Int64((parts[1] + parts[2]).filter(\.isNumber))
                hasSeparator = true
            } else if raw.allSatisfy(\.isNumber) {
                guard hasCurrency || allowBareDigits else { return nil }
                value = Int64(raw)
                hasSeparator = false
            } else {
                return nil
            }
            guard let value, (1_000...999_999_999).contains(value) else { return nil }
            return Token(value: value, hasSeparator: hasSeparator, hasCurrency: hasCurrency)
        }
    }

    /// OCR often splits “TỔNG CỘNG” and “58.000” of one row into two lines.
    static func pairedLine(_ lines: [OCRLine], _ plain: [String], _ index: Int) -> Int? {
        var sawBoxes = false
        var best: (line: Int, x: CGFloat)?
        if let label = lines[index].box {
            for (other, line) in lines.enumerated() where other != index {
                guard let box = line.box else { continue }
                sawBoxes = true
                guard amountOnly.matches(mask(plain[other])), box.minX >= label.minX else { continue }
                let overlap = min(label.maxY, box.maxY) - max(label.minY, box.minY)
                guard overlap / min(label.height, box.height) >= 0.5 else { continue }
                if best == nil || box.minX < best!.x { best = (other, box.minX) }
            }
        }
        if let best { return best.line }
        guard !sawBoxes, index + 1 < plain.count, amountOnly.matches(mask(plain[index + 1])) else { return nil }
        return index + 1
    }

    static func amounts(_ lines: [OCRLine], _ plain: [String]) -> [Amount] {
        var found: [Int64: Amount] = [:]
        var loose: [(value: Int64, hasCurrency: Bool, line: Int)] = []

        func record(_ value: Int64, _ confidence: Double, _ line: Int) {
            if let known = found[value],
               known.confidence > confidence || (known.confidence == confidence && known.line > line) { return }
            found[value] = Amount(value: value, confidence: confidence, line: line)
        }

        for (index, text) in plain.enumerated() {
            switch classify(text) {
            case .excluded: continue
            case .other:
                loose += tokens(text, allowBareDigits: false).map { ($0.value, $0.hasCurrency, index) }
            case .labelled(let base):
                var row = tokens(text, allowBareDigits: true)
                var paired = false
                if row.isEmpty, let other = pairedLine(lines, plain, index) {
                    row = tokens(plain[other], allowBareDigits: true)
                    paired = !row.isEmpty
                }
                // “Tổng cộng 3 món 58.000”: the amount is the last number of the row.
                guard let token = row.last else { continue }
                record(token.value, clamp(
                    base + (token.hasCurrency ? 0.03 : 0) - (paired ? 0.05 : 0)
                        - (token.hasSeparator || token.hasCurrency ? 0 : 0.05), 0, 0.99), index)
            }
        }

        if found.isEmpty {
            // Nothing is labelled as a total, so the largest amount is a weak guess.
            let ranked = loose.sorted { ($0.value, $0.line) > ($1.value, $1.line) }
            for (rank, entry) in ranked.enumerated() {
                record(entry.value, (rank == 0 ? 0.45 : 0.3) + (entry.hasCurrency ? 0.05 : 0), entry.line)
            }
        } else {
            for entry in loose where found[entry.value] == nil { record(entry.value, 0.3, entry.line) }
        }
        return found.values.sorted { ($0.confidence, $0.line) > ($1.confidence, $1.line) }
    }
}

// MARK: - Dates

private extension ReceiptParser {
    static let numericDate = Pattern(#"(?<!\d)(\d{1,2})\s?([/\-.])\s?(\d{1,2})\s?\2\s?(\d{4}|\d{2})(?!\d)"#)
    static let isoDate = Pattern(#"(?<!\d)(\d{4})-(\d{2})-(\d{2})(?!\d)"#)
    static let longDate = Pattern(#"ngay\s*(\d{1,2})\s*thang\s*(\d{1,2})\s*nam\s*(\d{4})"#)
    static let clock = Pattern(#"(?<!\d)(\d{1,2})\s?[:h]\s?(\d{2})(?:\s?:\s?(\d{2}))?(?:\s?(am|pm))?(?!\d)"#)
    static let dateKeyword = Pattern(#"\b(?:ngay|date|thoi gian|gio|time|in luc|vao|ra)\b"#)

    static let utc: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(secondsFromGMT: 0)!
        return calendar
    }()

    struct FoundDate { var midnightUTC: Date; var shortYear: Bool }

    static func findDates(_ line: String) -> [FoundDate] {
        func make(_ year: String, _ month: String, _ day: String) -> FoundDate? {
            guard var y = Int(year), let m = Int(month), let d = Int(day) else { return nil }
            let short = year.count == 2
            if short { y += 2000 }
            let parts = DateComponents(year: y, month: m, day: d)
            guard (2000...2099).contains(y), parts.isValidDate(in: utc), let date = utc.date(from: parts)
            else { return nil }
            return FoundDate(midnightUTC: date, shortYear: short)
        }
        return isoDate.all(in: line).compactMap { make($0[1], $0[2], $0[3]) }
            + longDate.all(in: line).compactMap { make($0[3], $0[2], $0[1]) }
            + numericDate.all(in: line).compactMap { make($0[4], $0[3], $0[1]) }
    }

    /// Seconds after midnight. “12.03.25” is a date and never a clock time.
    static func findTime(_ line: String) -> TimeInterval? {
        let masked = numericDate.replace(in: line) { String(repeating: " ", count: $0.utf16.count) }
        for match in clock.all(in: masked) {
            guard var hour = Int(match[1]), let minute = Int(match[2]) else { continue }
            if match[4] == "pm", hour < 12 { hour += 12 }
            if match[4] == "am", hour == 12 { hour = 0 }
            if hour < 24, minute < 60 { return TimeInterval(hour * 3600 + minute * 60) }
        }
        return nil
    }

    static func dates(_ plain: [String], captureTime: Date?, offset: TimeInterval) -> [Moment] {
        var unique: [Date: Moment] = [:]
        for (index, line) in plain.enumerated() {
            let found = findDates(line)
            guard !found.isEmpty else { continue }
            let time = findTime(line)
            let hasKeyword = dateKeyword.matches(line)
            for date in found {
                let start = date.midnightUTC.addingTimeInterval(-offset)
                let sameDay = captureTime.map { (0..<86_400).contains($0.timeIntervalSince(start)) } ?? false
                let value = if let time { start.addingTimeInterval(time) }
                    else if sameDay { captureTime! }
                    else { start.addingTimeInterval(12 * 3600) }
                let confidence = clamp(
                    0.7 + (hasKeyword ? 0.15 : 0) + (time == nil ? 0 : 0.05) - (date.shortYear ? 0.1 : 0), 0, 0.95)
                if let known = unique[value], known.confidence >= confidence { continue }
                unique[value] = Moment(value: value, confidence: confidence, line: index, hasTime: time != nil)
            }
        }
        return unique.values.sorted {
            $0.confidence != $1.confidence ? $0.confidence > $1.confidence : $0.line < $1.line
        }
    }
}

// MARK: - Merchant

private extension ReceiptParser {
    static let boilerplate = Pattern(#"\b(?:hoa don|phieu|receipt|invoice|bill|ban hang|gtgt|cam on|thank|welcome|xin chao|hen gap lai|wifi|password|website|email|ngay|date|gio|thu ngan|nhan vien|khach hang|so ban|quay|pos|stt|mst|ma so thue|hotline|tel|sdt|dt|fax|zalo|vat|tax)\b"#)
    static let webAddress = Pattern(#"(?:www\.|https?:|@|\.com\b|\.vn\b)"#)
    static let tableHeader = Pattern(#"\b(?:stt|ten hang|mat hang|don gia|so luong|sl|dvt|thanh tien)\b"#)
    static let addressPrefix = Pattern(#"^(?:dia chi|d\/c|dc|add(?:ress)?|dchi)\b"#)
    static let addressShort = Pattern(#"(?:^|[\s,])(?:tp|q|p|f|h|tx|x)\.\s?[a-z0-9]"#)
    // “12 Nguyen Hue 1” is an address; “7 Eleven” is not.
    static let houseNumber = Pattern(#"^\d+[a-z]?(?:[/-]\d+[a-z]?)*\s+\S+\s+\S+"#)
    static let edges = Pattern(#"^[^\p{L}\p{N}]+|[^\p{L}\p{N})]+$"#)
    static let spaces = Pattern(#"\s+"#)

    static func isAddress(_ line: String) -> Bool {
        if addressPrefix.matches(line) || houseNumber.matches(line) { return true }
        return line.contains(",") && (line.contains(where: \.isNumber) || addressShort.matches(line))
    }

    static func isPlausible(_ text: String) -> Bool {
        guard (3...50).contains(text.count) else { return false }
        let plain = SuggestionKeys.plain(text)
        let letters = Double(text.filter(\.isLetter).count)
        let digits = Double(text.filter(\.isNumber).count)
        let visible = Double(text.filter { !$0.isWhitespace }.count)
        return letters >= 3 && digits / visible <= 0.4 && letters / visible >= 0.6
            && !boilerplate.matches(plain) && !webAddress.matches(plain) && !isAddress(plain)
            && findDates(plain).isEmpty
    }

    static func merchants(_ lines: [OCRLine], _ plain: [String]) -> [Merchant] {
        var result: [Merchant] = []
        for (index, line) in lines.prefix(8).enumerated() {
            // The item table starts below the shop's name.
            if tableHeader.all(in: plain[index]).count >= 2 { break }
            let text = edges.replace(in: spaces.replace(in: line.text) { _ in " " }) { _ in "" }.trimmed
            guard isPlausible(text) else { continue }
            let letters = text.filter(\.isLetter)
            let upper = letters.filter { String($0) == $0.uppercased() }.count
            let shouts = Double(upper) / Double(letters.count) >= 0.7
            let confidence = clamp(
                0.72 - Double(result.count) * 0.06 - Double(index) * 0.04 + (shouts ? 0.05 : 0), 0.3, 0.8)
            result.append(Merchant(value: text, confidence: confidence, line: index))
        }
        return result.sorted {
            $0.confidence != $1.confidence ? $0.confidence > $1.confidence : $0.line < $1.line
        }
    }
}

/// A compiled expression with just what the parser needs.
struct Pattern {
    struct Match {
        /// Group texts; a group that did not take part is empty.
        let groups: [String]
        /// End of the match in UTF-16 units.
        let end: Int
        subscript(_ index: Int) -> String { groups[index] }
    }

    private let expression: NSRegularExpression

    init(_ pattern: String) {
        // The patterns are literals in this file, so a failure is a programming error.
        expression = try! NSRegularExpression(pattern: pattern)
    }

    func matches(_ text: String) -> Bool {
        expression.firstMatch(in: text, range: NSRange(location: 0, length: text.utf16.count)) != nil
    }

    func first(in text: String) -> Match? { all(in: text).first }

    func all(in text: String) -> [Match] {
        let source = text as NSString
        return expression.matches(in: text, range: NSRange(location: 0, length: source.length)).map { match in
            Match(groups: (0..<match.numberOfRanges).map { index in
                let range = match.range(at: index)
                return range.location == NSNotFound ? "" : source.substring(with: range)
            }, end: NSMaxRange(match.range))
        }
    }

    func replace(in text: String, with replacement: (String) -> String) -> String {
        let result = NSMutableString(string: text)
        let range = NSRange(location: 0, length: result.length)
        for match in expression.matches(in: text, range: range).reversed() {
            result.replaceCharacters(in: match.range, with: replacement(result.substring(with: match.range)))
        }
        return result as String
    }
}
