import SwiftUI

/// The Billet wordmark from docs/brand/logo.md, drawn in its own coordinate space (y from 60 to 200).
struct Wordmark: View {
    var height: CGFloat = 30

    var body: some View {
        Canvas { context, size in
            context.scaleBy(x: size.height / 140, y: size.height / 140)
            context.translateBy(x: 0, y: -60)
            let ink = GraphicsContext.Shading.color(Theme.text)
            context.stroke(Self.strokes, with: ink, lineWidth: 18)
            context.fill(Path(CGRect(x: 122.46, y: 71.66, width: 20.88, height: 20.88)), with: ink)
            context.fill(
                Path(ellipseIn: CGRect(x: 32.4, y: 132.4, width: 35.2, height: 35.2)),
                with: .color(Theme.coral))
        }
        .frame(width: height * 422.33 / 140, height: height)
        .accessibilityElement()
        .accessibilityLabel("Billet")
        .accessibilityAddTraits(.isImage)
    }

    private static let strokes = Path { path in
        func line(_ points: (CGFloat, CGFloat)...) {
            path.move(to: CGPoint(x: points[0].0, y: points[0].1))
            for point in points.dropFirst() { path.addLine(to: CGPoint(x: point.0, y: point.1)) }
        }
        // b
        path.move(to: CGPoint(x: 9, y: 150))
        path.addArc(center: CGPoint(x: 50, y: 150), radius: 41, startAngle: .degrees(180),
                    endAngle: .degrees(90), clockwise: false)
        path.addLine(to: CGPoint(x: 9, y: 191))
        path.closeSubpath()
        line((9, 60), (9, 150))
        // i, l, l
        line((132.9, 100), (132.9, 200))
        line((174.8, 60), (174.8, 200))
        line((216.7, 60), (216.7, 200))
        // e
        line((258.6, 150), (336.6, 150))
        path.addArc(center: CGPoint(x: 297.6, y: 150), radius: 39, startAngle: .degrees(0),
                    endAngle: .degrees(41.2), clockwise: true)
        // t
        line((380.33, 72), (380.33, 167))
        path.addArc(center: CGPoint(x: 404.33, y: 167), radius: 24, startAngle: .degrees(180),
                    endAngle: .degrees(90), clockwise: true)
        path.addLine(to: CGPoint(x: 422.33, y: 191))
        line((360.33, 109), (420.33, 109))
    }
}
