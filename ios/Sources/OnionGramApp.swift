import SwiftUI
import UIKit
import WebKit

@main
struct OnionGramApp: App {
    @StateObject private var cfg = OnionConfigStore.shared
    @StateObject private var router = OnionRouterEngine.shared
    @StateObject private var host = OnionHostService.shared

    var body: some Scene {
        WindowGroup {
            MainTabContainer(cfg: cfg, router: router, host: host)
                .preferredColorScheme(cfg.isLight ? .light : .dark)
                .onAppear {
                    if cfg.routerAutoStart && cfg.routerProfile != "direct" && !router.isRunning {
                        router.start(port: cfg.routerLocalPort)
                    }
                }
        }
    }
}

struct MainTabContainer: View {
    @ObservedObject var cfg: OnionConfigStore
    @ObservedObject var router: OnionRouterEngine
    @ObservedObject var host: OnionHostService
    @State private var tab = 1 // Open directly on onionRouter / Settings feel, with Telegram right next to it

    var body: some View {
        TabView(selection: $tab) {
            TelegramWebContainerView(cfg: cfg, router: router)
                .tabItem {
                    Label("Чаты", systemImage: "message.fill")
                }
                .tag(0)

            ZStack {
                OnionBackdropView(cfg: cfg)
                VStack(spacing: 0) {
                    HStack {
                        Text("onionRouter")
                            .font(.system(size: 24, weight: .bold))
                            .foregroundColor(cfg.textPrimary)
                        Spacer()
                        if router.isRunning, let n = router.activeNode {
                            Text("\(n.pingMs) мс")
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundColor(Color(red: 0.06, green: 0.72, blue: 0.50))
                                .padding(.horizontal, 10)
                                .padding(.vertical, 4)
                                .background(Color(red: 0.06, green: 0.72, blue: 0.50).opacity(0.18))
                                .clipShape(Capsule())
                        }
                    }
                    .padding(.horizontal, 18)
                    .padding(.top, 10)
                    .padding(.bottom, 6)

                    OnionRouterView(cfg: cfg, router: router)
                }
            }
            .tabItem {
                Label("onionRouter", systemImage: "network")
            }
            .tag(1)

            OnionSettingsRootView(cfg: cfg, router: router, host: host)
                .tabItem {
                    Label("Настройки", systemImage: "gearshape.fill")
                }
                .tag(2)
        }
        .tint(cfg.accentColor)
    }
}

struct TelegramWebContainerView: View {
    @ObservedObject var cfg: OnionConfigStore
    @ObservedObject var router: OnionRouterEngine
    @State private var reloadToken = UUID()

    var body: some View {
        ZStack {
            OnionBackdropView(cfg: cfg)
            VStack(spacing: 0) {
                HStack(spacing: 10) {
                    Text("onionGram")
                        .font(.system(size: 18, weight: .bold))
                        .foregroundColor(cfg.textPrimary)
                    Spacer()
                    Button {
                        let link = router.directTgProxyLink
                        if let u = URL(string: link), !link.isEmpty {
                            UIApplication.shared.open(u)
                        } else {
                            router.start(port: cfg.routerLocalPort)
                        }
                    } label: {
                        HStack(spacing: 5) {
                            Circle()
                                .fill(router.isRunning ? Color(red: 0.06, green: 0.72, blue: 0.50) : Color.gray)
                                .frame(width: 7, height: 7)
                            Text(router.isRunning ? "onionRouter • \(router.activeNode?.pingMs ?? 0) мс" : "Вкл onionRouter")
                                .font(.system(size: 12, weight: .semibold))
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(Color.white.opacity(0.09))
                        .foregroundColor(cfg.textPrimary)
                        .clipShape(Capsule())
                    }

                    Button {
                        reloadToken = UUID()
                    } label: {
                        Image(systemName: "arrow.clockwise")
                            .font(.system(size: 14, weight: .semibold))
                            .foregroundColor(cfg.textPrimary)
                            .padding(7)
                            .background(Color.white.opacity(0.09))
                            .clipShape(Circle())
                    }
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 8)

                TelegramWebView(url: URL(string: "https://web.telegram.org/k/")!)
                    .id(reloadToken)
                    .ignoresSafeArea(edges: .bottom)
            }
        }
    }
}

struct TelegramWebView: UIViewRepresentable {
    let url: URL

    func makeUIView(context: Context) -> WKWebView {
        let conf = WKWebViewConfiguration()
        conf.allowsInlineMediaPlayback = true
        let wv = WKWebView(frame: .zero, configuration: conf)
        wv.isOpaque = false
        wv.backgroundColor = .black
        wv.scrollView.backgroundColor = .black
        wv.load(URLRequest(url: url))
        return wv
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {}
}
