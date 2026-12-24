import Foundation

/// Keys for places and merchants. The server derives the same ones, so both sides must agree byte
/// for byte; the shared vectors in the Expo app's `test-vectors.json` are the reference.
enum SuggestionKeys {
    static let placePrecision = 7
    private static let alphabet = Array("0123456789bcdefghjkmnpqrstuvwxyz")

    static func geohash(latitude: Double, longitude: Double, precision: Int = placePrecision) -> String? {
        guard (-90...90).contains(latitude), (-180...180).contains(longitude),
              (1...12).contains(precision)
        else { return nil }
        var ranges = (longitude: (-180.0, 180.0), latitude: (-90.0, 90.0))
        var hash = ""
        var bits = 0
        for index in 0..<(precision * 5) {
            // Bits alternate between the axes, longitude first.
            let bit: Int
            if index.isMultiple(of: 2) {
                bit = halve(&ranges.longitude, toward: longitude)
            } else {
                bit = halve(&ranges.latitude, toward: latitude)
            }
            bits = bits << 1 | bit
            if index % 5 == 4 {
                hash.append(alphabet[bits])
                bits = 0
            }
        }
        return hash
    }

    private static func halve(_ range: inout (Double, Double), toward value: Double) -> Int {
        let middle = (range.0 + range.1) / 2
        if value >= middle {
            range.0 = middle
            return 1
        }
        range.1 = middle
        return 0
    }

    /// Lowercase without Vietnamese diacritics, `đ` included. Punctuation stays.
    static func plain(_ text: String) -> String {
        let scalars = text.decomposedStringWithCanonicalMapping.unicodeScalars.filter {
            !$0.properties.generalCategory.isMark
        }
        return String(String.UnicodeScalarView(scalars))
            .replacingOccurrences(of: "đ", with: "d")
            .replacingOccurrences(of: "Đ", with: "d")
            .lowercased()
    }

    /// `Circle K (Q.1)` → `circle k q 1`, or `nil` when no letter or digit is left.
    static func merchant(_ name: String?) -> String? {
        guard let name else { return nil }
        let words = plain(name).unicodeScalars.split {
            !($0.properties.generalCategory.isLetter || $0.properties.generalCategory.isNumber)
        }
        return words.map { String(String.UnicodeScalarView($0)) }.joined(separator: " ").nonBlank
    }
}

extension Unicode.GeneralCategory {
    var isMark: Bool { [.nonspacingMark, .spacingMark, .enclosingMark].contains(self) }
    var isLetter: Bool {
        [.uppercaseLetter, .lowercaseLetter, .titlecaseLetter, .modifierLetter, .otherLetter].contains(self)
    }
    var isNumber: Bool { [.decimalNumber, .letterNumber, .otherNumber].contains(self) }
}
