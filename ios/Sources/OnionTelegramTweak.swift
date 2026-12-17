import SwiftUI
import UIKit

@objc(OnionGramBootstrapper)
public final class OnionGramBootstrapper: NSObject {
    private static var installed = false
    private static var overlayController: OnionTelegramOverlayManager?

    @objc public static func installTweak() {
        guard !installed else { return }
        installed = true

        NotificationCenter.default.addObserver(
            forName: UIApplication.didBecomeActiveNotification,
            object: nil,
            queue: .main
        ) { _ in
            Self.attachIfNeeded()
        }

        // Also attach shortly after launch in case app is already active
        DispatchQueue.main.asyncAfter(deadline: .now() + 1.0) {
            Self.attachIfNeeded()
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + 2.5) {
            Self.attachIfNeeded()
        }
    }

    private static func attachIfNeeded() {
        let cfg = OnionConfigStore.shared
        let router = OnionRouterEngine.shared
        if cfg.routerAutoStart && cfg.routerProfile != "direct" && !router.isRunning {
            router.start(port: cfg.routerLocalPort)
        }
        if overlayController == nil {
            overlayController = OnionTelegramOverlayManager()
        }
        overlayController?.attachToKeyWindow()
    }

    static var frameworkBundle: Bundle {
        Bundle(for: OnionGramBootstrapper.self)
    }

    static func loadOnionLogo() -> UIImage? {
        if let img = UIImage(named: "OnionLogo", in: frameworkBundle, compatibleWith: nil) {
            return img
        }
        if let path = frameworkBundle.path(forResource: "OnionLogo", ofType: "png"),
           let img = UIImage(contentsOfFile: path) {
            return img
        }
        return UIImage(named: "OnionLogo")
    }
}

/// Pass-through window/view that renders Spark stars / Winter snow over the entire Telegram iOS UI
private final class OnionPassThroughView: UIView {
    override func hitTest(_ point: CGPoint, with event: UIEvent?) -> UIView? {
        return nil
    }
}

/// Manages the live Spark/Winter backdrop overlay and the draggable Liquid Glass onionGram pill button inside Telegram.app
final class OnionTelegramOverlayManager: NSObject {
    private weak var attachedWindow: UIWindow?
    private var effectsHost: UIHostingController<OnionLiveEffectsOverlay>?
    private var effectsContainer: OnionPassThroughView?
    private var floatingButton: UIView?
    private var statusDot: UIView?
    private var statusTimer: Timer?
    private var isPresentingSettings = false

    func attachToKeyWindow() {
        guard let window = Self.findKeyWindow() else { return }
        if attachedWindow === window, floatingButton?.superview === window {
            window.bringSubviewToFront(effectsContainer!)
            window.bringSubviewToFront(floatingButton!)
            return
        }

        effectsContainer?.removeFromSuperview()
        floatingButton?.removeFromSuperview()
        attachedWindow = window

        // 1. Live Spark Stars / Winter Snow pass-through layer across the entire Telegram UI
        let container = OnionPassThroughView(frame: window.bounds)
        container.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        container.backgroundColor = .clear
        container.isUserInteractionEnabled = false

        let host = UIHostingController(rootView: OnionLiveEffectsOverlay(cfg: OnionConfigStore.shared))
        host.view.backgroundColor = .clear
        host.view.frame = container.bounds
        host.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        host.view.isUserInteractionEnabled = false
        container.addSubview(host.view)
        window.addSubview(container)
        self.effectsHost = host
        self.effectsContainer = container

        // 2. Draggable Liquid Glass onionGram quick-access button
        let btnSize: CGFloat = 48
        let safeTop = window.safeAreaInsets.top
        let startX = window.bounds.width - btnSize - 12
        let startY = max(safeTop + 56, 118)

        let pill = UIView(frame: CGRect(x: startX, y: startY, width: btnSize, height: btnSize))
        pill.layer.cornerRadius = 15
        pill.layer.cornerCurve = .continuous
        pill.clipsToBounds = false
        pill.layer.shadowColor = UIColor.black.cgColor
        pill.layer.shadowOpacity = 0.45
        pill.layer.shadowRadius = 10
        pill.layer.shadowOffset = CGSize(width: 0, height: 4)

        let blur = UIVisualEffectView(effect: UIBlurEffect(style: .systemUltraThinMaterialDark))
        blur.frame = pill.bounds
        blur.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        blur.layer.cornerRadius = 15
        blur.layer.cornerCurve = .continuous
        blur.clipsToBounds = true
        blur.layer.borderWidth = 1.0
        blur.layer.borderColor = UIColor.white.withAlphaComponent(0.28).cgColor
        pill.addSubview(blur)

        let imgView = UIImageView(frame: pill.bounds.insetBy(dx: 5, dy: 5))
        imgView.contentMode = .scaleAspectFill
        imgView.layer.cornerRadius = 11
        imgView.layer.cornerCurve = .continuous
        imgView.clipsToBounds = true
        if let logo = OnionGramBootstrapper.loadOnionLogo() {
            imgView.image = logo
        } else {
            imgView.image = UIImage(systemName: "paperplane.fill")
            imgView.tintColor = .white
        }
        pill.addSubview(imgView)

        let dot = UIView(frame: CGRect(x: btnSize - 12, y: 2, width: 10, height: 10))
        dot.layer.cornerRadius = 5
        dot.layer.borderWidth = 1.5
        dot.layer.borderColor = UIColor.black.cgColor
        dot.backgroundColor = OnionRouterEngine.shared.isRunning ? UIColor(red: 0.06, green: 0.72, blue: 0.50, alpha: 1) : .systemGray
        pill.addSubview(dot)
        self.statusDot = dot

        let tap = UITapGestureRecognizer(target: self, action: #selector(handleTap))
        pill.addGestureRecognizer(tap)

        let pan = UIPanGestureRecognizer(target: self, action: #selector(handlePan(_:)))
        pill.addGestureRecognizer(pan)

        window.addSubview(pill)
        self.floatingButton = pill

        statusTimer?.invalidate()
        statusTimer = Timer.scheduledTimer(withTimeInterval: 2.0, repeats: true) { [weak self] _ in
            guard let self = self else { return }
            let running = OnionRouterEngine.shared.isRunning
            self.statusDot?.backgroundColor = running
                ? UIColor(red: 0.06, green: 0.72, blue: 0.50, alpha: 1)
                : .systemGray
            if let win = self.attachedWindow, let btn = self.floatingButton, let eff = self.effectsContainer {
                win.bringSubviewToFront(eff)
                win.bringSubviewToFront(btn)
            }
        }
    }

    @objc private func handleTap() {
        presentOnionSettings()
    }

    @objc private func handlePan(_ gr: UIPanGestureRecognizer) {
        guard let pill = floatingButton, let window = attachedWindow else { return }
        let delta = gr.translation(in: window)
        gr.setTranslation(.zero, in: window)

        var nextCenter = CGPoint(x: pill.center.x + delta.x, y: pill.center.y + delta.y)
        let pad: CGFloat = pill.bounds.width / 2 + 8
        let topPad = window.safeAreaInsets.top + pill.bounds.height / 2 + 8
        let botPad = window.bounds.height - window.safeAreaInsets.bottom - pill.bounds.height / 2 - 8
        nextCenter.x = min(max(nextCenter.x, pad), window.bounds.width - pad)
        nextCenter.y = min(max(nextCenter.y, topPad), botPad)
        pill.center = nextCenter

        if gr.state == .ended || gr.state == .cancelled {
            let snapX: CGFloat = nextCenter.x < window.bounds.width / 2 ? pad : (window.bounds.width - pad)
            UIView.animate(withDuration: 0.25, delay: 0, usingSpringWithDamping: 0.8, initialSpringVelocity: 0.4) {
                pill.center = CGPoint(x: snapX, y: nextCenter.y)
            }
        }
    }

    func presentOnionSettings() {
        guard !isPresentingSettings, let presenter = Self.topViewController() else { return }
        isPresentingSettings = true

        let root = OnionInjectedModalView(
            cfg: OnionConfigStore.shared,
            router: OnionRouterEngine.shared,
            host: OnionHostService.shared
        ) { [weak self] in
            self?.isPresentingSettings = false
            presenter.dismiss(animated: true)
        }
        let vc = UIHostingController(rootView: root)
        vc.modalPresentationStyle = .pageSheet
        if #available(iOS 15.0, *), let sheet = vc.sheetPresentationController {
            sheet.detents = [.large()]
            sheet.prefersGrabberVisible = true
        }
        vc.presentationController?.delegate = self
        presenter.present(vc, animated: true)
    }

    static func findKeyWindow() -> UIWindow? {
        for scene in UIApplication.shared.connectedScenes {
            if let ws = scene as? UIWindowScene {
                if let kw = ws.windows.first(where: { $0.isKeyWindow }) {
                    return kw
                }
                if let first = ws.windows.first {
                    return first
                }
            }
        }
        return nil
    }

    static func topViewController() -> UIViewController? {
        guard var top = findKeyWindow()?.rootViewController else { return nil }
        while let presented = top.presentedViewController {
            top = presented
        }
        return top
    }
}

extension OnionTelegramOverlayManager: UIAdaptivePresentationControllerDelegate {
    func presentationControllerDidDismiss(_ presentationController: UIPresentationController) {
        isPresentingSettings = false
    }
}

/// Transparent live overlay rendered directly over Telegram iOS (Spark stars / Winter snow)
struct OnionLiveEffectsOverlay: View {
    @ObservedObject var cfg: OnionConfigStore

    var body: some View {
        ZStack {
            if cfg.winterTheme {
                WinterSnowOverlayView()
                    .opacity(0.65)
            } else if cfg.sparkTheme {
                SparkStarfieldOverlayView()
                    .opacity(0.55)
            }
        }
        .ignoresSafeArea()
        .allowsHitTesting(false)
    }
}

private struct SparkStarfieldOverlayView: View {
    private let stars: [(x: CGFloat, y: CGFloat, r: CGFloat, speed: CGFloat, phase: Double)] = (0..<65).map { i in
        let s1 = Double((i * 73 + 19) % 1000) / 1000.0
        let s2 = Double((i * 137 + 41) % 1000) / 1000.0
        let s3 = Double((i * 53 + 7) % 100) / 100.0
        return (CGFloat(s1), CGFloat(s2), CGFloat(0.7 + s3 * 1.4), CGFloat(0.008 + s3 * 0.018), s1 * 6.28)
    }

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 30.0)) { timeline in
            let t = timeline.date.timeIntervalSinceReferenceDate
            Canvas { ctx, size in
                for s in stars {
                    let y = (s.y + CGFloat(t) * s.speed).truncatingRemainder(dividingBy: 1.0)
                    let twinkle = 0.25 + 0.65 * (0.5 + 0.5 * sin(t * 2.1 + s.phase))
                    let rect = CGRect(x: s.x * size.width, y: y * size.height, width: s.r * 2, height: s.r * 2)
                    ctx.fill(Path(ellipseIn: rect), with: .color(.white.opacity(twinkle)))
                }
            }
        }
    }
}

private struct WinterSnowOverlayView: View {
    private let flakes: [(x: CGFloat, y: CGFloat, r: CGFloat, speed: CGFloat, drift: Double)] = (0..<55).map { i in
        let s1 = Double((i * 89 + 13) % 1000) / 1000.0
        let s2 = Double((i * 151 + 29) % 1000) / 1000.0
        let s3 = Double((i * 47 + 11) % 100) / 100.0
        return (CGFloat(s1), CGFloat(s2), CGFloat(1.3 + s3 * 2.3), CGFloat(0.025 + s3 * 0.04), s1 * 6.28)
    }

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 30.0)) { timeline in
            let t = timeline.date.timeIntervalSinceReferenceDate
            Canvas { ctx, size in
                for f in flakes {
                    let y = (f.y + CGFloat(t) * f.speed).truncatingRemainder(dividingBy: 1.0)
                    let x = f.x * size.width + CGFloat(sin(t * 1.1 + f.drift)) * 14
                    let rect = CGRect(x: x, y: y * size.height, width: f.r * 2, height: f.r * 2)
                    ctx.fill(Path(ellipseIn: rect), with: .color(Color.white.opacity(0.62)))
                }
            }
        }
    }
}

/// Modal container for onionGram 2.0.0 settings presented over Telegram iOS
struct OnionInjectedModalView: View {
    @ObservedObject var cfg: OnionConfigStore
    @ObservedObject var router: OnionRouterEngine
    @ObservedObject var host: OnionHostService
    let onClose: () -> Void

    var body: some View {
        ZStack(alignment: .topTrailing) {
            OnionSettingsRootView(cfg: cfg, router: router, host: host)
                .preferredColorScheme(cfg.isLight ? .light : .dark)

            Button(action: onClose) {
                Image(systemName: "xmark")
                    .font(.system(size: 14, weight: .bold))
                    .foregroundColor(cfg.textPrimary)
                    .frame(width: 32, height: 32)
                    .background(.ultraThinMaterial, in: Circle())
            }
            .padding(.top, 14)
            .padding(.trailing, 16)
        }
    }
}
