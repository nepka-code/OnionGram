import SwiftUI

final class OnionConfigStore: ObservableObject {
    static let shared = OnionConfigStore()
    static let appName = "onionGram"
    static let version = "2.0.0"
    static let channelHandle = "@onion_gramm"
    static let channelURL = "https://t.me/onion_gramm"
    static let chatHandle = "@oniongramchat"
    static let chatURL = "https://t.me/oniongramchat"

    @AppStorage("ui_spark_theme") var sparkTheme: Bool = true
    @AppStorage("ui_winter_theme") var winterTheme: Bool = false
    @AppStorage("ui_dark_mode") var darkMode: Bool = true
    @AppStorage("ui_liquid_glass") var liquidGlass: Bool = true
    @AppStorage("ui_accent_hex") var accentHex: String = "#D4D4D8"
    @AppStorage("ui_card_radius") var cardRadius: Double = 20
    @AppStorage("ui_font_size") var fontSize: Double = 15
    @AppStorage("ui_square_avatars") var squareAvatars: Bool = false
    @AppStorage("ui_hide_phone") var hidePhone: Bool = true

    // Liquid Glass lab parameters
    @AppStorage("lg_refraction") var lgRefraction: Double = 0.85
    @AppStorage("lg_blur") var lgBlur: Double = 0.25
    @AppStorage("lg_chroma") var lgChroma: Double = 0.10
    @AppStorage("lg_fresnel") var lgFresnel: Double = 1.15

    // onionRouter settings
    @AppStorage("router_auto_start") var routerAutoStart: Bool = true
    @AppStorage("router_local_port") var routerLocalPort: Int = 8443
    @AppStorage("router_profile") var routerProfile: String = "auto" // auto | faketls | tor | direct
    @AppStorage("router_dpi_mode") var routerDpiMode: String = "standard" // standard | aggressive | off
    @AppStorage("router_strict_hmac") var routerStrictHmac: Bool = true
    @AppStorage("router_auto_failover") var routerAutoFailover: Bool = true
    @AppStorage("router_tcp_nodelay") var routerTcpNoDelay: Bool = true
    @AppStorage("router_prefer_443") var routerPrefer443: Bool = false
    @AppStorage("router_auto_rotate") var routerAutoRotate: Bool = false
    @AppStorage("router_custom_link") var routerCustomLink: String = ""

    // Privacy & Anti-block
    @AppStorage("ab_dpi_bypass") var dpiBypass: Bool = true
    @AppStorage("ab_mtproto_fallback") var mtprotoFallback: Bool = true
    @AppStorage("ab_disable_ads") var disableAds: Bool = true
    @AppStorage("ab_force_download") var forceDownload: Bool = true
    @AppStorage("priv_ghost_mode") var ghostMode: Bool = true
    @AppStorage("priv_hide_typing") var hideTyping: Bool = false
    @AppStorage("priv_anti_delete") var antiDelete: Bool = true
    @AppStorage("priv_anti_edit") var antiEdit: Bool = true
    @AppStorage("priv_strip_exif") var stripExif: Bool = true

    // Funstat OSINT
    @AppStorage("funstat_enabled") var funstatEnabled: Bool = true
    @AppStorage("funstat_token") var funstatToken: String = ""

    // OnionHost
    @AppStorage("host_bot_token") var hostBotToken: String = ""
    @AppStorage("host_bot_code") var hostBotCode: String = "/start = Привет! Бот работает на onionGram iOS 2.0.0.\n/info = Сервер OnionHost iOS онлайн."

    var isLight: Bool { !darkMode && !sparkTheme && !winterTheme }
    var accentColor: Color { Color(hex: accentHex) ?? Color(white: 0.84) }
    var bgColor: Color { isLight ? Color(red: 0.95, green: 0.95, blue: 0.97) : Color.black }
    var cardColor: Color { isLight ? Color.white : Color(red: 0.08, green: 0.08, blue: 0.09) }
    var textPrimary: Color { isLight ? Color(red: 0.07, green: 0.07, blue: 0.08) : Color.white }
    var textSecondary: Color { isLight ? Color(red: 0.42, green: 0.42, blue: 0.44) : Color(red: 0.54, green: 0.54, blue: 0.56) }

    static let accentPresets: [(String, String)] = [
        ("Spark", "#D4D4D8"),
        ("Telegram", "#3B82F6"),
        ("Изумруд", "#10B981"),
        ("Onion", "#8B5CF6"),
        ("Циан", "#06B6D4"),
        ("Белый", "#F4F4F5"),
        ("Рубин", "#EF4444"),
        ("Янтарь", "#F59E0B"),
    ]
}

extension Color {
    init?(hex: String) {
        let s = hex.trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: "#", with: "")
        guard s.count == 6, let val = UInt64(s, radix: 16) else { return nil }
        let r = Double((val >> 16) & 0xFF) / 255.0
        let g = Double((val >> 8) & 0xFF) / 255.0
        let b = Double(val & 0xFF) / 255.0
        self.init(red: r, green: g, blue: b)
    }
}
