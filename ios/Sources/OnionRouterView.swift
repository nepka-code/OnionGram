import SwiftUI
import UIKit

struct OnionRouterView: View {
    @ObservedObject var cfg: OnionConfigStore
    @ObservedObject var router: OnionRouterEngine
    @State private var toastMsg: String = ""
    @State private var portInput: String = "8443"
    @State private var customLink: String = ""

    private let emerald = Color(red: 0.06, green: 0.72, blue: 0.50)

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                // 1. LIVE TELEMETRY HERO CARD
                OnionSectionHeader(title: "Состояние и телеметрия onionRouter", cfg: cfg)
                VStack(alignment: .leading, spacing: 12) {
                    HStack {
                        VStack(alignment: .leading, spacing: 3) {
                            Text(router.isRunning ? "onionRouter активен • Без VPN" : "onionRouter готов к запуску")
                                .font(.system(size: 16, weight: .semibold))
                                .foregroundColor(cfg.textPrimary)
                            Text(router.isRunning && router.activeNode != nil
                                 ? "127.0.0.1:\(router.localPort) -> \(router.activeNode!.host):\(router.activeNode!.port)\nSNI: \(router.activeNode!.domain)"
                                 : router.statusText)
                                .font(.system(size: 12.5))
                                .foregroundColor(router.isRunning ? emerald : cfg.textSecondary)
                        }
                        Spacer()
                    }

                    // 4 Live Metrics Tiles
                    HStack(spacing: 8) {
                        metricTile(value: router.isRunning && router.activeNode != nil ? "\(router.activeNode!.pingMs) мс" : "—", label: "Пинг", highlight: router.isRunning)
                        metricTile(value: "\(router.verifiedPool.count)", label: "Узлы", highlight: false)
                        metricTile(value: "\(router.activeConnections)", label: "Потоки", highlight: false)
                        metricTile(value: String(format: "%.1f КБ", Double(router.totalBytes) / 1024.0), label: "Трафик", highlight: false)
                    }

                    // ON / OFF / RESTART Control Bar
                    HStack(spacing: 8) {
                        Button {
                            if let p = Int(portInput), p >= 1024, p <= 65535 { cfg.routerLocalPort = p }
                            if !router.isRunning { router.start(port: cfg.routerLocalPort) }
                        } label: {
                            HStack(spacing: 6) {
                                if router.isBusy && !router.isRunning {
                                    ProgressView().tint(.white).scaleEffect(0.8)
                                }
                                Text(router.isRunning ? "Вкл • Активен" : "Вкл")
                                    .font(.system(size: 13.5, weight: .semibold))
                            }
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background(router.isRunning ? emerald.opacity(0.22) : cfg.accentColor)
                            .foregroundColor(router.isRunning ? emerald : (cfg.isLight ? .white : .black))
                            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                        }
                        .disabled(router.isBusy)

                        Button {
                            router.stop()
                            flash("onionRouter выключен")
                        } label: {
                            Text("Выкл")
                                .font(.system(size: 13.5, weight: .semibold))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 10)
                                .background(Color.white.opacity(0.08))
                                .foregroundColor(cfg.textPrimary.opacity(router.isRunning ? 1.0 : 0.45))
                                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                        }
                        .disabled(!router.isRunning || router.isBusy)

                        Button {
                            if let p = Int(portInput), p >= 1024, p <= 65535 { cfg.routerLocalPort = p }
                            router.restart(port: cfg.routerLocalPort)
                        } label: {
                            HStack(spacing: 5) {
                                if router.isBusy {
                                    ProgressView().tint(cfg.textPrimary).scaleEffect(0.75)
                                }
                                Text("Перезапуск")
                                    .font(.system(size: 13.5, weight: .semibold))
                            }
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background(Color.white.opacity(0.08))
                            .foregroundColor(cfg.textPrimary)
                            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                        }
                        .disabled(router.isBusy)
                    }

                    // REAL PING CHECK + SWITCH NODE
                    HStack(spacing: 8) {
                        Button {
                            router.realPingCheck()
                        } label: {
                            HStack(spacing: 6) {
                                if router.isPinging {
                                    ProgressView().tint(cfg.isLight ? .white : .black).scaleEffect(0.8)
                                }
                                Text(router.isPinging ? "Проверка пинга..." : "Проверить пинг")
                                    .font(.system(size: 13.5, weight: .semibold))
                            }
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background(cfg.accentColor)
                            .foregroundColor(cfg.isLight ? .white : .black)
                            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                        }
                        .disabled(router.isPinging)

                        Button {
                            router.switchNextNode()
                            flash("Переключение узла...")
                        } label: {
                            Text("Сменить узел")
                                .font(.system(size: 13.5, weight: .semibold))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 10)
                                .background(Color.white.opacity(0.08))
                                .foregroundColor(cfg.textPrimary)
                                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                        }
                    }

                    // RESCAN + APPLY TO NATIVE TELEGRAM IOS (1-TAP!)
                    HStack(spacing: 8) {
                        Button {
                            router.rescanPool()
                        } label: {
                            Text("Обновить пул")
                                .font(.system(size: 13, weight: .medium))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 9)
                                .background(Color.white.opacity(0.07))
                                .foregroundColor(cfg.textPrimary)
                                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                        }
                        .disabled(router.isBusy)

                        Button {
                            let link = router.directTgProxyLink
                            if let url = URL(string: link), !link.isEmpty {
                                UIApplication.shared.open(url)
                            } else {
                                flash("Сначала нажмите «Вкл»")
                            }
                        } label: {
                            Text("В Telegram iOS")
                                .font(.system(size: 13, weight: .semibold))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 9)
                                .background(emerald.opacity(0.18))
                                .foregroundColor(emerald)
                                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                        }

                        Button {
                            let link = router.tgProxyLink
                            if !link.isEmpty {
                                UIPasteboard.general.string = link
                                flash("tg://proxy скопирована")
                            } else {
                                flash("Сначала нажмите «Вкл»")
                            }
                        } label: {
                            Text("Копия")
                                .font(.system(size: 13, weight: .medium))
                                .padding(.horizontal, 14)
                                .padding(.vertical, 9)
                                .background(Color.white.opacity(0.07))
                                .foregroundColor(cfg.textPrimary)
                                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                        }
                    }

                    // LIVE PING SPINNER / RESULT PANEL
                    if router.isPinging || router.lastPingReport != nil {
                        HStack(spacing: 10) {
                            if router.isPinging {
                                ProgressView().tint(emerald)
                                Text("Реальная проверка пинга (3 раунда TCP + Fake-TLS HMAC)...")
                                    .font(.system(size: 12.5))
                                    .foregroundColor(cfg.textPrimary)
                            } else if let rep = router.lastPingReport {
                                Text(rep.summary)
                                    .font(.system(size: 12.5, weight: .medium))
                                    .foregroundColor(rep.ok ? emerald : Color.red)
                            }
                            Spacer()
                        }
                        .padding(11)
                        .background(Color.white.opacity(0.06))
                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    }
                }
                .padding(16)
                .onionCard(cfg)

                // 2. LIVE VERIFIED FAKE-TLS RELAY POOL
                OnionSectionHeader(title: "Пул проверенных узлов (\(router.verifiedPool.count))", cfg: cfg)
                VStack(spacing: 0) {
                    if router.verifiedPool.isEmpty {
                        Text("Нажмите «Вкл» или «Обновить пул», чтобы найти и криптопроверить живые Fake-TLS узлы.")
                            .font(.system(size: 13))
                            .foregroundColor(cfg.textSecondary)
                            .padding(16)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    } else {
                        ForEach(Array(router.verifiedPool.prefix(10).enumerated()), id: \.element.id) { idx, node in
                            let isSel = router.isRunning && idx == router.poolIndex
                            Button {
                                router.selectNode(at: idx)
                                flash("Узел: \(node.host) (\(node.pingMs) мс)")
                            } label: {
                                HStack(spacing: 12) {
                                    Circle()
                                        .fill(isSel ? emerald : (node.pingMs < 260 ? Color.blue : Color.gray))
                                        .frame(width: 8, height: 8)
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text("\(node.host):\(node.port)")
                                            .font(.system(size: 14, weight: isSel ? .bold : .regular))
                                            .foregroundColor(cfg.textPrimary)
                                        Text("SNI: \(node.domain)\(isSel ? " • активен" : "")")
                                            .font(.system(size: 12))
                                            .foregroundColor(isSel ? emerald : cfg.textSecondary)
                                    }
                                    Spacer()
                                    Text("\(node.pingMs) мс")
                                        .font(.system(size: 13.5, weight: .semibold))
                                        .foregroundColor(isSel ? emerald : cfg.textSecondary)
                                }
                                .padding(.horizontal, 16)
                                .padding(.vertical, 11)
                                .background(isSel ? emerald.opacity(0.10) : Color.clear)
                            }
                            if idx < min(router.verifiedPool.count, 10) - 1 {
                                Divider().background(Color.white.opacity(0.08)).padding(.leading, 36)
                            }
                        }
                    }
                }
                .onionCard(cfg)

                // 3. DPI FRAGMENTATION PROFILE
                OnionSectionHeader(title: "Профиль фрагментации DPI (TLS ClientHello)", cfg: cfg)
                HStack(spacing: 6) {
                    dpiPill("Стандарт (5+11)", key: "standard")
                    dpiPill("Агрессив. (5+3+6)", key: "aggressive")
                    dpiPill("Выкл", key: "off")
                }
                .padding(10)
                .onionCard(cfg)

                // 4. ROUTER SWITCHES
                OnionSectionHeader(title: "Тонкая настройка маршрутизатора", cfg: cfg)
                VStack(spacing: 0) {
                    OnionToggleRow(title: "Автозапуск onionRouter при старте", subtitle: "Автоматически поднимать локальный мост", isOn: $cfg.routerAutoStart, cfg: cfg)
                    OnionToggleRow(title: "Фрагментация TLS ClientHello", subtitle: "Безопасный обход ТСПУ DPI по границе TLS", isOn: $cfg.dpiBypass, cfg: cfg)
                    OnionToggleRow(title: "Криптопроверка HMAC-SHA256", subtitle: "Отсев поддельных и нерабочих релеев", isOn: $cfg.routerStrictHmac, cfg: cfg)
                    OnionToggleRow(title: "Умный авто-откат (Auto-Failover)", subtitle: "Watchdog каждые 45 сек + авто-переключение", isOn: $cfg.routerAutoFailover, cfg: cfg)
                    OnionToggleRow(title: "Ускорение TCP_NODELAY + KeepAlive", subtitle: "Минимальная задержка и защита от обрывов", isOn: $cfg.routerTcpNoDelay, cfg: cfg)
                    OnionToggleRow(title: "Приоритет порта 443 (HTTPS)", subtitle: "Предпочитать узлы на порту 443", isOn: $cfg.routerPrefer443, cfg: cfg, showDivider: false)
                }
                .onionCard(cfg)

                // 5. PORT & CUSTOM tg://proxy IMPORTER
                OnionSectionHeader(title: "Порт моста и свой узел (tg://proxy)", cfg: cfg)
                VStack(alignment: .leading, spacing: 10) {
                    TextField("Порт (8443)", text: $portInput)
                        .keyboardType(.numberPad)
                        .padding(11)
                        .background(Color.white.opacity(0.07))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                        .foregroundColor(cfg.textPrimary)

                    HStack(spacing: 8) {
                        TextField("tg://proxy?server=...&port=443&secret=ee...", text: $customLink)
                            .autocapitalization(.none)
                            .disableAutocorrection(true)
                            .padding(11)
                            .background(Color.white.opacity(0.07))
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                            .foregroundColor(cfg.textPrimary)

                        Button("Подключить") {
                            cfg.routerCustomLink = customLink
                            router.importCustomProxy(customLink) { _, msg in
                                flash(msg)
                            }
                        }
                        .font(.system(size: 13.5, weight: .semibold))
                        .padding(.horizontal, 14)
                        .padding(.vertical, 11)
                        .background(cfg.accentColor)
                        .foregroundColor(cfg.isLight ? .white : .black)
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                    }
                }
                .padding(14)
                .onionCard(cfg)

                // 6. LIVE EVENT CONSOLE
                OnionSectionHeader(title: "Журнал событий onionRouter", cfg: cfg)
                VStack(alignment: .leading, spacing: 10) {
                    Text(router.logs.isEmpty ? "Журнал пуст." : router.logs.suffix(20).joined(separator: "\n"))
                        .font(.system(size: 11.5, design: .monospaced))
                        .foregroundColor(cfg.textSecondary)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(10)
                        .background(Color.black.opacity(0.45))
                        .clipShape(RoundedRectangle(cornerRadius: 10))

                    HStack(spacing: 8) {
                        Button("Копия диагностики") {
                            UIPasteboard.general.string = router.diagnosticsReport()
                            flash("Диагностика скопирована")
                        }
                        .font(.system(size: 13, weight: .medium))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .background(Color.white.opacity(0.08))
                        .foregroundColor(cfg.textPrimary)
                        .clipShape(RoundedRectangle(cornerRadius: 10))

                        Button("Очистить") {
                            router.clearLogs()
                        }
                        .font(.system(size: 13, weight: .medium))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .background(Color.white.opacity(0.08))
                        .foregroundColor(cfg.textPrimary)
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                    }
                }
                .padding(14)
                .onionCard(cfg)

                Spacer(minLength: 28)
            }
            .padding(.horizontal, 16)
        }
        .onAppear {
            portInput = "\(cfg.routerLocalPort)"
            customLink = cfg.routerCustomLink
        }
        .overlay(alignment: .bottom) {
            if !toastMsg.isEmpty {
                Text(toastMsg)
                    .font(.system(size: 13.5, weight: .medium))
                    .foregroundColor(.white)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 10)
                    .background(Color(white: 0.14).opacity(0.95))
                    .clipShape(Capsule())
                    .padding(.bottom, 16)
            }
        }
    }

    private func metricTile(value: String, label: String, highlight: Bool) -> some View {
        VStack(spacing: 3) {
            Text(value)
                .font(.system(size: 14.5, weight: .bold))
                .foregroundColor(highlight ? emerald : cfg.textPrimary)
                .lineLimit(1)
                .minimumScaleFactor(0.75)
            Text(label)
                .font(.system(size: 11))
                .foregroundColor(cfg.textSecondary)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 9)
        .background(Color.white.opacity(0.06))
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
    }

    private func dpiPill(_ label: String, key: String) -> some View {
        let active = cfg.routerDpiMode == key
        return Button {
            cfg.routerDpiMode = key
            cfg.dpiBypass = (key != "off")
            flash("DPI: \(label)")
        } label: {
            Text(label)
                .font(.system(size: 12, weight: .semibold))
                .frame(maxWidth: .infinity)
                .padding(.vertical, 9)
                .background(active ? cfg.accentColor : Color.white.opacity(0.07))
                .foregroundColor(active ? (cfg.isLight ? .white : .black) : cfg.textSecondary)
                .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
        }
    }

    private func flash(_ msg: String) {
        toastMsg = msg
        DispatchQueue.main.asyncAfter(deadline: .now() + 2.4) {
            if toastMsg == msg { toastMsg = "" }
        }
    }
}
