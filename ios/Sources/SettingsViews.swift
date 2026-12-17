import SwiftUI
import UIKit

struct OnionSettingsRootView: View {
    @ObservedObject var cfg: OnionConfigStore
    @ObservedObject var router: OnionRouterEngine
    @ObservedObject var host: OnionHostService

    private let emerald = Color(red: 0.06, green: 0.72, blue: 0.50)

    var body: some View {
        NavigationStack {
            ZStack {
                OnionBackdropView(cfg: cfg)
                ScrollView {
                    VStack(spacing: 0) {
                        // Centered Hero Brand (Real textured onionGram squircle icon + onionGram + 2.0.0)
                        VStack(spacing: 8) {
                            if let uiImg = OnionGramBootstrapper.loadOnionLogo() {
                                Image(uiImage: uiImg)
                                    .resizable()
                                    .scaledToFill()
                                    .frame(width: 82, height: 82)
                                    .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 22, style: .continuous)
                                            .strokeBorder(Color.white.opacity(0.18), lineWidth: 1)
                                    )
                                    .shadow(color: .black.opacity(0.5), radius: 14, y: 6)
                            } else {
                                RoundedRectangle(cornerRadius: 22, style: .continuous)
                                    .fill(Color(white: 0.16))
                                    .frame(width: 82, height: 82)
                                    .overlay(Image(systemName: "paperplane.fill").font(.system(size: 34)).foregroundColor(.white))
                            }
                            Text(OnionConfigStore.appName)
                                .font(.system(size: 23, weight: .semibold))
                                .foregroundColor(cfg.textPrimary)
                            Text(OnionConfigStore.version)
                                .font(.system(size: 13.5))
                                .foregroundColor(cfg.textSecondary)
                        }
                        .padding(.top, 14)
                        .padding(.bottom, 16)

                        // Categories Card (EXACT Android v2.0.0 order: Кастомизация -> onionRouter -> Funstat -> Анти-блок -> Приватность -> OnionHost -> Инструменты)
                        OnionSectionHeader(title: "Категории", cfg: cfg)
                        VStack(spacing: 0) {
                            NavigationLink {
                                ZStack { OnionBackdropView(cfg: cfg); CustomizationView(cfg: cfg) }
                                    .navigationTitle("Кастомизация")
                                    .navigationBarTitleDisplayMode(.inline)
                            } label: {
                                catRow(icon: "paintpalette", title: "Кастомизация", badge: cfg.winterTheme ? "Winter" : (cfg.sparkTheme ? "Spark" : (cfg.darkMode ? "Тёмная" : "Светлая")), green: false)
                            }
                            rowDiv()

                            NavigationLink {
                                ZStack { OnionBackdropView(cfg: cfg); OnionRouterView(cfg: cfg, router: router) }
                                    .navigationTitle("onionRouter")
                                    .navigationBarTitleDisplayMode(.inline)
                            } label: {
                                catRow(icon: "network", title: "onionRouter", badge: router.isRunning ? "\(router.activeNode?.pingMs ?? 0) мс" : "", green: router.isRunning)
                            }
                            rowDiv()

                            NavigationLink {
                                ZStack { OnionBackdropView(cfg: cfg); FunstatView(cfg: cfg) }
                                    .navigationTitle("Анализ Funstat")
                                    .navigationBarTitleDisplayMode(.inline)
                            } label: {
                                catRow(icon: "chart.xyaxis.line", title: "Анализ Funstat", badge: "", green: false)
                            }
                            rowDiv()

                            NavigationLink {
                                ZStack { OnionBackdropView(cfg: cfg); AntiblockView(cfg: cfg, router: router) }
                                    .navigationTitle("Анти-блок")
                                    .navigationBarTitleDisplayMode(.inline)
                            } label: {
                                catRow(icon: "lock.open", title: "Анти-блок", badge: "", green: false)
                            }
                            rowDiv()

                            NavigationLink {
                                ZStack { OnionBackdropView(cfg: cfg); PrivacyView(cfg: cfg) }
                                    .navigationTitle("Приватность")
                                    .navigationBarTitleDisplayMode(.inline)
                            } label: {
                                catRow(icon: "checkmark.shield", title: "Приватность", badge: cfg.ghostMode ? "Ghost" : "", green: cfg.ghostMode)
                            }
                            rowDiv()

                            NavigationLink {
                                ZStack { OnionBackdropView(cfg: cfg); OnionHostView(cfg: cfg, host: host) }
                                    .navigationTitle("OnionHost")
                                    .navigationBarTitleDisplayMode(.inline)
                            } label: {
                                catRow(icon: "server.rack", title: "OnionHost", badge: host.isBotRunning ? "Активен" : "", green: host.isBotRunning)
                            }
                            rowDiv()

                            NavigationLink {
                                ZStack { OnionBackdropView(cfg: cfg); SecurityToolsView(cfg: cfg) }
                                    .navigationTitle("Инструменты защиты")
                                    .navigationBarTitleDisplayMode(.inline)
                            } label: {
                                catRow(icon: "square.grid.2x2", title: "Инструменты защиты", badge: "", green: false)
                            }
                        }
                        .onionCard(cfg)

                        // 2 Side-by-Side Links Cards (@onion_gramm + @oniongramchat)
                        OnionSectionHeader(title: "Ссылки onionGram", cfg: cfg)
                        HStack(spacing: 10) {
                            linkBlock(icon: "megaphone", title: "Официальный канал", handle: OnionConfigStore.channelHandle, sub: "Новости и релизы", urlStr: OnionConfigStore.channelURL)
                            linkBlock(icon: "bubble.left.and.bubble.right", title: "Чат канала", handle: OnionConfigStore.chatHandle, sub: "Общение и помощь", urlStr: OnionConfigStore.chatURL)
                        }

                        Spacer(minLength: 32)
                    }
                    .padding(.horizontal, 16)
                }
            }
            .navigationBarHidden(true)
        }
    }

    private func catRow(icon: String, title: String, badge: String, green: Bool) -> some View {
        HStack(spacing: 14) {
            Image(systemName: icon)
                .font(.system(size: 18, weight: .medium))
                .foregroundColor(cfg.textSecondary)
                .frame(width: 24)
            Text(title)
                .font(.system(size: 15.5))
                .foregroundColor(cfg.textPrimary)
            Spacer()
            if !badge.isEmpty {
                Text(badge)
                    .font(.system(size: 13, weight: green ? .semibold : .regular))
                    .foregroundColor(green ? emerald : cfg.textSecondary)
            }
            Image(systemName: "chevron.right")
                .font(.system(size: 12, weight: .semibold))
                .foregroundColor(cfg.textSecondary.opacity(0.55))
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 13.5)
        .contentShape(Rectangle())
    }

    private func rowDiv() -> some View {
        Divider().background(Color.white.opacity(0.08)).padding(.leading, 54)
    }

    private func linkBlock(icon: String, title: String, handle: String, sub: String, urlStr: String) -> some View {
        Button {
            if let u = URL(string: urlStr) { UIApplication.shared.open(u) }
        } label: {
            VStack(alignment: .leading, spacing: 5) {
                Image(systemName: icon)
                    .font(.system(size: 19, weight: .medium))
                    .foregroundColor(cfg.accentColor)
                Text(title)
                    .font(.system(size: 13.5, weight: .bold))
                    .foregroundColor(cfg.textPrimary)
                    .lineLimit(1)
                Text(handle)
                    .font(.system(size: 12.5, weight: .semibold))
                    .foregroundColor(cfg.accentColor)
                Text(sub)
                    .font(.system(size: 11))
                    .foregroundColor(cfg.textSecondary)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(14)
            .onionCard(cfg)
        }
    }
}

// MARK: - Customization
struct CustomizationView: View {
    @ObservedObject var cfg: OnionConfigStore

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                OnionSectionHeader(title: "Реальный Liquid Glass (iOS Material + Fresnel)", cfg: cfg)
                VStack(spacing: 0) {
                    OnionToggleRow(title: "Включить Liquid Glass", subtitle: "Стеклянные карточки и преломление на всех экранах", isOn: $cfg.liquidGlass, cfg: cfg, showDivider: false)
                }
                .onionCard(cfg)

                VStack(spacing: 12) {
                    LiquidGlassLabView(cfg: cfg)
                    VStack(alignment: .leading, spacing: 6) {
                        HStack { Text("Скругление карточек").font(.system(size: 13.5)).foregroundColor(cfg.textPrimary); Spacer(); Text("\(Int(cfg.cardRadius)) pt").font(.system(size: 13)).foregroundColor(cfg.textSecondary) }
                        Slider(value: $cfg.cardRadius, in: 10...26, step: 1).tint(cfg.accentColor)
                        HStack { Text("Размер шрифта").font(.system(size: 13.5)).foregroundColor(cfg.textPrimary); Spacer(); Text("\(Int(cfg.fontSize)) pt").font(.system(size: 13)).foregroundColor(cfg.textSecondary) }
                        Slider(value: $cfg.fontSize, in: 12...20, step: 1).tint(cfg.accentColor)
                    }
                }
                .padding(14)
                .onionCard(cfg)
                .padding(.top, 10)

                OnionSectionHeader(title: "Темы", cfg: cfg)
                VStack(spacing: 0) {
                    OnionToggleRow(title: "Тема Spark", subtitle: "Чёрный AMOLED-фон с движущимися звёздами", isOn: Binding(
                        get: { cfg.sparkTheme },
                        set: { v in cfg.sparkTheme = v; if v { cfg.winterTheme = false; cfg.darkMode = true } }
                    ), cfg: cfg)
                    OnionToggleRow(title: "Тема Winter", subtitle: "Тёмный фон с падающим снегом", isOn: Binding(
                        get: { cfg.winterTheme },
                        set: { v in cfg.winterTheme = v; if v { cfg.sparkTheme = false; cfg.darkMode = true } }
                    ), cfg: cfg)
                    OnionToggleRow(title: "Тёмная тема", subtitle: "Ночной AMOLED-режим", isOn: Binding(
                        get: { cfg.darkMode },
                        set: { v in cfg.darkMode = v; if !v { cfg.sparkTheme = false; cfg.winterTheme = false } }
                    ), cfg: cfg, showDivider: false)
                }
                .onionCard(cfg)

                OnionSectionHeader(title: "Основной цвет", cfg: cfg)
                LazyVGrid(columns: Array(repeating: GridItem(.flexible()), count: 4), spacing: 12) {
                    ForEach(OnionConfigStore.accentPresets, id: \.1) { name, hex in
                        Button {
                            cfg.accentHex = hex
                        } label: {
                            VStack(spacing: 5) {
                                Circle()
                                    .fill(Color(hex: hex) ?? .gray)
                                    .frame(width: 34, height: 34)
                                    .overlay(Circle().stroke(cfg.accentHex.lowercased() == hex.lowercased() ? cfg.textPrimary : Color.clear, lineWidth: 2.5))
                                Text(name)
                                    .font(.system(size: 11))
                                    .foregroundColor(cfg.textSecondary)
                            }
                        }
                    }
                }
                .padding(14)
                .onionCard(cfg)

                Spacer(minLength: 28)
            }
            .padding(.horizontal, 16)
        }
    }
}

// MARK: - Funstat OSINT
struct FunstatView: View {
    @ObservedObject var cfg: OnionConfigStore
    @StateObject private var service = FunstatService()
    @State private var query: String = ""

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                OnionSectionHeader(title: "Токен и OSINT-поиск (Telelog / Funstat)", cfg: cfg)
                VStack(spacing: 10) {
                    TextField("Ваш JWT-токен Telelog / Funstat", text: $cfg.funstatToken)
                        .autocapitalization(.none)
                        .disableAutocorrection(true)
                        .padding(11)
                        .background(Color.white.opacity(0.07))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                        .foregroundColor(cfg.textPrimary)

                    HStack(spacing: 8) {
                        TextField("@username или User ID", text: $query)
                            .autocapitalization(.none)
                            .disableAutocorrection(true)
                            .padding(11)
                            .background(Color.white.opacity(0.07))
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                            .foregroundColor(cfg.textPrimary)

                        Button {
                            service.lookup(query: query, token: cfg.funstatToken)
                        } label: {
                            if service.isLoading {
                                ProgressView().tint(cfg.isLight ? .white : .black)
                            } else {
                                Text("Поиск").font(.system(size: 14, weight: .semibold))
                            }
                        }
                        .padding(.horizontal, 16)
                        .padding(.vertical, 11)
                        .background(cfg.accentColor)
                        .foregroundColor(cfg.isLight ? .white : .black)
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                    }

                    if !service.errorMessage.isEmpty {
                        Text(service.errorMessage)
                            .font(.system(size: 13))
                            .foregroundColor(.red)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
                .padding(14)
                .onionCard(cfg)

                if let d = service.dossier {
                    OnionSectionHeader(title: "Досье пользователя", cfg: cfg)
                    VStack(alignment: .leading, spacing: 10) {
                        Text(d.displayName).font(.system(size: 18, weight: .bold)).foregroundColor(cfg.textPrimary)
                        Text("\(d.username.isEmpty ? "" : "\(d.username) • ")ID: \(d.userId)").font(.system(size: 13)).foregroundColor(cfg.textSecondary)
                        HStack(spacing: 8) {
                            statBox("\(d.totalMessages)", "Сообщ.")
                            statBox("\(d.groupMessages)", "В группах")
                            statBox("\(d.totalGroups)", "Группы")
                            statBox("\(d.adminGroups)", "Админ")
                        }
                        if !d.usernames.isEmpty {
                            Text("История @username: \(d.usernames.joined(separator: ", "))")
                                .font(.system(size: 12.5))
                                .foregroundColor(cfg.textSecondary)
                        }
                        if !d.names.isEmpty {
                            Text("История имён: \(d.names.joined(separator: ", "))")
                                .font(.system(size: 12.5))
                                .foregroundColor(cfg.textSecondary)
                        }
                    }
                    .padding(14)
                    .onionCard(cfg)
                }

                Spacer(minLength: 28)
            }
            .padding(.horizontal, 16)
        }
    }

    private func statBox(_ v: String, _ l: String) -> some View {
        VStack(spacing: 2) {
            Text(v).font(.system(size: 15, weight: .bold)).foregroundColor(cfg.accentColor)
            Text(l).font(.system(size: 11)).foregroundColor(cfg.textSecondary)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 8)
        .background(Color.white.opacity(0.06))
        .clipShape(RoundedRectangle(cornerRadius: 10))
    }
}

// MARK: - Anti-Block & Privacy
struct AntiblockView: View {
    @ObservedObject var cfg: OnionConfigStore
    @ObservedObject var router: OnionRouterEngine

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                OnionSectionHeader(title: "Обход ограничений и DPI", cfg: cfg)
                VStack(spacing: 0) {
                    OnionToggleRow(title: "Фрагментация TLS ClientHello", subtitle: "Разбивает пакет по границе 5+11 для обхода ТСПУ", isOn: $cfg.dpiBypass, cfg: cfg)
                    OnionToggleRow(title: "Резервный MTProto-прокси", subtitle: "Автоматический подбор рабочего релея", isOn: $cfg.mtprotoFallback, cfg: cfg)
                    OnionToggleRow(title: "Убрать рекламу в каналах", subtitle: "Скрывать спонсорские блоки", isOn: $cfg.disableAds, cfg: cfg)
                    OnionToggleRow(title: "Сохранение защищённых медиа", subtitle: "Снятие ограничений на сохранение", isOn: $cfg.forceDownload, cfg: cfg, showDivider: false)
                }
                .onionCard(cfg)
            }
            .padding(.horizontal, 16)
        }
    }
}

struct PrivacyView: View {
    @ObservedObject var cfg: OnionConfigStore

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                OnionSectionHeader(title: "Анонимность и защита данных", cfg: cfg)
                VStack(spacing: 0) {
                    OnionToggleRow(title: "Режим Призрака (Ghost Mode)", subtitle: "Скрывать статус «В сети» и прочтение", isOn: $cfg.ghostMode, cfg: cfg)
                    OnionToggleRow(title: "Скрыть набор текста", subtitle: "Не отправлять индикатор «печатает...»", isOn: $cfg.hideTyping, cfg: cfg)
                    OnionToggleRow(title: "Сохранять удалённые сообщения", subtitle: "Локальное кэширование удалённых сообщений", isOn: $cfg.antiDelete, cfg: cfg)
                    OnionToggleRow(title: "Сохранять историю правок", subtitle: "Фиксация прошлых версий сообщений", isOn: $cfg.antiEdit, cfg: cfg)
                    OnionToggleRow(title: "Очищать EXIF у фото", subtitle: "Удаление GPS и модели iPhone перед отправкой", isOn: $cfg.stripExif, cfg: cfg)
                    OnionToggleRow(title: "Скрывать номер телефона", subtitle: "Маскировать номер в профилях", isOn: $cfg.hidePhone, cfg: cfg, showDivider: false)
                }
                .onionCard(cfg)
            }
            .padding(.horizontal, 16)
        }
    }
}

// MARK: - OnionHost
struct OnionHostView: View {
    @ObservedObject var cfg: OnionConfigStore
    @ObservedObject var host: OnionHostService

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                OnionSectionHeader(title: "Управление Telegram-ботом (@BotFather)", cfg: cfg)
                VStack(spacing: 10) {
                    TextField("Токен бота (123456:ABC...)", text: $cfg.hostBotToken)
                        .autocapitalization(.none)
                        .disableAutocorrection(true)
                        .padding(11)
                        .background(Color.white.opacity(0.07))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                        .foregroundColor(cfg.textPrimary)

                    TextEditor(text: $cfg.hostBotCode)
                        .font(.system(size: 12.5, design: .monospaced))
                        .frame(height: 110)
                        .scrollContentBackground(.hidden)
                        .padding(8)
                        .background(Color.black.opacity(0.45))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                        .foregroundColor(cfg.textPrimary)

                    HStack(spacing: 8) {
                        Button("Проверить токен") {
                            host.verifyToken(cfg.hostBotToken)
                        }
                        .font(.system(size: 13.5, weight: .medium))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(Color.white.opacity(0.08))
                        .foregroundColor(cfg.textPrimary)
                        .clipShape(RoundedRectangle(cornerRadius: 12))

                        Button(host.isBotRunning ? "Остановить бота" : "Запустить бота") {
                            if host.isBotRunning { host.stopBot() }
                            else { host.startBot(token: cfg.hostBotToken, code: cfg.hostBotCode) }
                        }
                        .font(.system(size: 13.5, weight: .semibold))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(cfg.accentColor)
                        .foregroundColor(cfg.isLight ? .white : .black)
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                    }
                }
                .padding(14)
                .onionCard(cfg)

                OnionSectionHeader(title: "Консоль логов", cfg: cfg)
                VStack(alignment: .leading, spacing: 10) {
                    Text(host.logs.suffix(25).joined(separator: "\n"))
                        .font(.system(size: 11.5, design: .monospaced))
                        .foregroundColor(cfg.textSecondary)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(10)
                        .background(Color.black.opacity(0.45))
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                    Button("Очистить консоль") { host.clearLogs() }
                        .font(.system(size: 13))
                        .foregroundColor(cfg.textSecondary)
                }
                .padding(14)
                .onionCard(cfg)
            }
            .padding(.horizontal, 16)
        }
    }
}

// MARK: - Security Tools
struct SecurityToolsView: View {
    @ObservedObject var cfg: OnionConfigStore
    @State private var generated = "Нажмите кнопку для генерации"

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                OnionSectionHeader(title: "Генератор паролей и алиасов", cfg: cfg)
                VStack(spacing: 12) {
                    Text(generated)
                        .font(.system(size: 14, design: .monospaced))
                        .foregroundColor(cfg.textPrimary)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(12)
                        .background(Color.black.opacity(0.45))
                        .clipShape(RoundedRectangle(cornerRadius: 12))

                    HStack(spacing: 8) {
                        Button("Пароль 20 симв.") {
                            generated = SecretGenerator.password(length: 20)
                            UIPasteboard.general.string = generated
                        }
                        .font(.system(size: 13.5, weight: .semibold))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(cfg.accentColor)
                        .foregroundColor(cfg.isLight ? .white : .black)
                        .clipShape(RoundedRectangle(cornerRadius: 12))

                        Button("Свой алиас") {
                            generated = SecretGenerator.alias()
                            UIPasteboard.general.string = generated
                        }
                        .font(.system(size: 13.5, weight: .medium))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(Color.white.opacity(0.08))
                        .foregroundColor(cfg.textPrimary)
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                    }
                }
                .padding(14)
                .onionCard(cfg)
            }
            .padding(.horizontal, 16)
        }
    }
}
