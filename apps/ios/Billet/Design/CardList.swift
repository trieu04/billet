import SwiftUI

/// An inset grouped list on the app's canvas, with rows in the card colour.
struct CardList<Content: View>: View {
    @ViewBuilder let content: Content

    var body: some View {
        List { Group { content }.listRowBackground(Theme.card) }
            .contentMargins(.top, 12, for: .scrollContent)
            .listSectionSpacing(20)
            .scrollContentBackground(.hidden)
            .canvas()
            .foregroundStyle(Theme.text)
    }
}
