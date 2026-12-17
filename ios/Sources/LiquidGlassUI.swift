import SwiftUI

/// Pure AMOLED Spark starfield / Winter snow backdrop (ZERO ugly red/blue blobs!)
struct OnionBackdropView: View {
    @ObservedObject var cfg: OnionConfigStore

    private struct Star {
        let x: Double
        let y: Double
        let r: Double
        let speed: Double
        let phase: Double
    }

    private let stars: [Star] = (0..<64).map { i in
        let seed = Double(i + 1) * 1.6180339
        return Star(
            x: (sin(seed * 12.9898) * 43758.5453).truncatingRemainder(dividingBy: 1.0).magnitude,
            y: (sin(seed * 78.233) * 19341.1234).truncatingRemainder(dividingBy: 1.0).magnitude,
            r: 1.0 + Double(i % 3) * 0.65,
            speed: 0.008 + Double(i % 7) * 0.003,
            phase: Double(i) * 0.7
        )
    }

    var body: some View {
        ZStack {
            cfg.bgColor.ignoresSafeArea()
            if cfg.sparkTheme || cfg.winterTheme {
                TimelineView(.animation(minimumInterval: 1.0 / 30.0)) { tl in
                    let t = tl.date.timeIntervalSinceReferenceDate
                    Canvas { ctx, size in
                        for s in stars {
                            let yNorm = cfg.winterTheme
                                ? (s.y + t * s.speed * 1.4).truncatingRemainder(dividingBy: 1.0)
                                : (s.y + t * s.speed * 0.25).truncatingRemainder(dividingBy: 1.0)
                            let xOff = cfg.winterTheme ? sin(t * 0.9 + s.phase) * 10.0 : 0.0
                            let pt = CGPoint(x: s.x * size.width + xOff, y: yNorm * size.height)
                            let alpha = 0.28 + 0.55 * (0.5 + 0.5 * sin(t * 1.8 + s.phase))
                            let rect = CGRect(x: pt.x, y: pt.y, width: s.r * 2, height: s.r * 2)
                            ctx.fill(Path(ellipseIn: rect), with: .color(.white.opacity(alpha)))
                        }
                    }
                }
                .ignoresSafeArea()
                .allowsHitTesting(false)
            }
        }
    }
}

/// Native iOS Liquid Glass card modifier (exteraGram AMOLED + .ultraThinMaterial + Fresnel specular edge)
struct OnionGlassCardModifier: ViewModifier {
    @ObservedObject var cfg: OnionConfigStore
    var cornerRadius: CGFloat?

    func body(content: Content) -> some View {
        let r = cornerRadius ?? CGFloat(min(26, max(10, cfg.cardRadius)))
        content
            .background {
                if cfg.liquidGlass {
                    RoundedRectangle(cornerRadius: r, style: .continuous)
                        .fill(.ultraThinMaterial)
                        .overlay(
                            RoundedRectangle(cornerRadius: r, style: .continuous)
                                .fill(cfg.isLight ? Color.white.opacity(0.45) : Color(white: 0.10).opacity(0.55))
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: r, style: .continuous)
                                .strokeBorder(
                                    LinearGradient(
                                        colors: [
                                            Color.white.opacity(cfg.isLight ? 0.65 : 0.24),
                                            Color.white.opacity(cfg.isLight ? 0.15 : 0.05),
                                            Color.white.opacity(cfg.isLight ? 0.35 : 0.12)
                                        ],
                                        startPoint: .topLeading,
                                        endPoint: .bottomTrailing
                                    ),
                                    lineWidth: 1.0
                                )
                        )
                } else {
                    RoundedRectangle(cornerRadius: r, style: .continuous)
                        .fill(cfg.cardColor)
                }
            }
            .clipShape(RoundedRectangle(cornerRadius: r, style: .continuous))
    }
}

extension View {
    func onionCard(_ cfg: OnionConfigStore, radius: CGFloat? = nil) -> some View {
        modifier(OnionGlassCardModifier(cfg: cfg, cornerRadius: radius))
    }
}

/// Interactive Draggable Liquid Glass Lens Lab (clean architectural grid, ZERO red/blue blobs)
struct LiquidGlassLabView: View {
    @ObservedObject var cfg: OnionConfigStore
    @State private var lensOffset: CGSize = .zero

    var body: some View {
        GeometryReader { geo in
            ZStack {
                Color(red: 0.043, green: 0.045, blue: 0.055)
                Canvas { ctx, size in
                    let step: CGFloat = 20
                    var x: CGFloat = step
                    while x < size.width {
                        var p = Path()
                        p.move(to: CGPoint(x: x, y: 0))
                        p.addLine(to: CGPoint(x: x, y: size.height))
                        ctx.stroke(p, with: .color(.white.opacity(0.07)), lineWidth: 1)
                        x += step
                    }
                    var y: CGFloat = step
                    while y < size.height {
                        var p = Path()
                        p.move(to: CGPoint(x: 0, y: y))
                        p.addLine(to: CGPoint(x: size.width, y: y))
                        ctx.stroke(p, with: .color(.white.opacity(0.07)), lineWidth: 1)
                        y += step
                    }
                }

                VStack(spacing: 4) {
                    Text("onionGram Liquid Glass")
                        .font(.system(size: 20, weight: .semibold))
                        .foregroundColor(.white)
                    Text("Потяните линзу пальцем")
                        .font(.system(size: 12))
                        .foregroundColor(Color(white: 0.56))
                }

                RoundedRectangle(cornerRadius: 24, style: .continuous)
                    .fill(.ultraThinMaterial)
                    .frame(width: 150, height: 74)
                    .overlay(
                        RoundedRectangle(cornerRadius: 24, style: .continuous)
                            .strokeBorder(
                                LinearGradient(
                                    colors: [.white.opacity(0.55), .white.opacity(0.10), .white.opacity(0.32)],
                                    startPoint: .topLeading,
                                    endPoint: .bottomTrailing
                                ),
                                lineWidth: 1.5
                            )
                    )
                    .shadow(color: .black.opacity(0.45), radius: 14, y: 6)
                    .offset(lensOffset)
                    .gesture(
                        DragGesture()
                            .onChanged { v in
                                let maxX = max(20, (geo.size.width - 150) / 2)
                                let maxY = max(14, (geo.size.height - 74) / 2)
                                lensOffset = CGSize(
                                    width: min(maxX, max(-maxX, v.translation.width)),
                                    height: min(maxY, max(-maxY, v.translation.height))
                                )
                            }
                    )
            }
        }
        .frame(height: 168)
        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .strokeBorder(Color.white.opacity(0.10), lineWidth: 1)
        )
    }
}

struct OnionSectionHeader: View {
    let title: String
    @ObservedObject var cfg: OnionConfigStore
    var body: some View {
        Text(title)
            .font(.system(size: 13.5, weight: .medium))
            .foregroundColor(cfg.isLight ? Color(white: 0.35) : Color(white: 0.88))
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 12)
            .padding(.top, 14)
            .padding(.bottom, 6)
    }
}

struct OnionToggleRow: View {
    let title: String
    let subtitle: String
    @Binding var isOn: Bool
    @ObservedObject var cfg: OnionConfigStore
    var showDivider: Bool = true

    var body: some View {
        VStack(spacing: 0) {
            Toggle(isOn: $isOn) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.system(size: 15))
                        .foregroundColor(cfg.textPrimary)
                    if !subtitle.isEmpty {
                        Text(subtitle)
                            .font(.system(size: 12))
                            .foregroundColor(cfg.textSecondary)
                    }
                }
            }
            .tint(Color(red: 0.06, green: 0.72, blue: 0.50))
            .padding(.horizontal, 16)
            .padding(.vertical, 11)

            if showDivider {
                Divider()
                    .background(Color.white.opacity(0.08))
                    .padding(.leading, 16)
            }
        }
    }
}
