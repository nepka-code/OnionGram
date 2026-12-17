import Foundation
import SwiftUI

// MARK: - Funstat / Telelog OSINT Client
struct FunstatDossier {
    let userId: Int64
    let displayName: String
    let username: String
    let totalMessages: Int
    let groupMessages: Int
    let totalGroups: Int
    let adminGroups: Int
    let usernames: [String]
    let names: [String]
}

final class FunstatService: ObservableObject {
    @Published var isLoading = false
    @Published var dossier: FunstatDossier?
    @Published var errorMessage: String = ""

    func lookup(query: String, token: String) {
        let cleanToken = token.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanToken.isEmpty else {
            errorMessage = "Введите ваш API-токен Telelog / Funstat."
            return
        }
        let clean = query.trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: "https://t.me/", with: "")
            .replacingOccurrences(of: "t.me/", with: "")
            .trimmingCharacters(in: CharacterSet(charactersIn: "@"))
        guard !clean.isEmpty else {
            errorMessage = "Введите ID или @username."
            return
        }

        isLoading = true
        errorMessage = ""
        dossier = nil

        Task {
            do {
                let uid: Int64
                var baseObj: [String: Any] = [:]
                if let num = Int64(clean) {
                    uid = num
                } else {
                    let enc = clean.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? clean
                    let res = try await getJSON("/users/resolve_username?name=\(enc)", token: cleanToken)
                    if let arr = res["data"] as? [[String: Any]], let first = arr.first {
                        baseObj = first
                    } else if let d = res["data"] as? [String: Any] {
                        baseObj = d
                    }
                    uid = (baseObj["id"] as? Int64) ?? Int64(baseObj["id"] as? Int ?? 0)
                    guard uid != 0 else {
                        throw NSError(domain: "Funstat", code: 404, userInfo: [NSLocalizedDescriptionKey: "Аккаунт @\(clean) не найден в базе Telelog."])
                    }
                }

                let statsRoot = try await getJSON("/users/\(uid)/stats_min", token: cleanToken)
                let obj = (statsRoot["data"] as? [String: Any]) ?? statsRoot
                let fn = (obj["first_name"] as? String ?? baseObj["first_name"] as? String ?? "").trimmingCharacters(in: .whitespaces)
                let ln = (obj["last_name"] as? String ?? baseObj["last_name"] as? String ?? "").trimmingCharacters(in: .whitespaces)
                let uname = (obj["username"] as? String ?? baseObj["username"] as? String ?? "").trimmingCharacters(in: .whitespaces)
                let fullName = [fn, ln].filter { !$0.isEmpty }.joined(separator: " ")

                var uList: [String] = []
                if let uRoot = try? await getJSON("/users/\(uid)/usernames", token: cleanToken),
                   let arr = uRoot["data"] as? [[String: Any]] {
                    uList = arr.compactMap { item in
                        let v = (item["username"] as? String ?? item["name"] as? String ?? "").trimmingCharacters(in: .whitespaces)
                        return v.isEmpty ? nil : (v.hasPrefix("@") ? v : "@\(v)")
                    }
                }
                var nList: [String] = []
                if let nRoot = try? await getJSON("/users/\(uid)/names", token: cleanToken),
                   let arr = nRoot["data"] as? [[String: Any]] {
                    nList = arr.compactMap { item in
                        let s = [item["first_name"] as? String ?? "", item["last_name"] as? String ?? ""].filter { !$0.isEmpty }.joined(separator: " ")
                        return s.isEmpty ? (item["name"] as? String) : s
                    }
                }

                let d = FunstatDossier(
                    userId: uid,
                    displayName: fullName.isEmpty ? "ID \(uid)" : fullName,
                    username: uname.isEmpty ? "" : "@\(uname)",
                    totalMessages: obj["total_msg_count"] as? Int ?? 0,
                    groupMessages: obj["msg_in_groups_count"] as? Int ?? 0,
                    totalGroups: obj["total_groups"] as? Int ?? 0,
                    adminGroups: obj["adm_in_groups"] as? Int ?? 0,
                    usernames: uList,
                    names: nList
                )
                await MainActor.run {
                    self.isLoading = false
                    self.dossier = d
                }
            } catch {
                await MainActor.run {
                    self.isLoading = false
                    self.errorMessage = error.localizedDescription
                }
            }
        }
    }

    private func getJSON(_ endpoint: String, token: String) async throws -> [String: Any] {
        guard let url = URL(string: "https://telelog.org/api/v1" + endpoint) else {
            throw NSError(domain: "Funstat", code: -1, userInfo: [NSLocalizedDescriptionKey: "Некорректный URL"])
        }
        var req = URLRequest(url: url, timeoutInterval: 14)
        req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        req.setValue("application/json", forHTTPHeaderField: "Accept")
        req.setValue("onionGram-iOS/2.0.0", forHTTPHeaderField: "User-Agent")
        let (data, resp) = try await URLSession.shared.data(for: req)
        if let http = resp as? HTTPURLResponse, http.statusCode >= 400 {
            throw NSError(domain: "Funstat", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: "Ошибка Telelog API (\(http.statusCode))"])
        }
        return (try? JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
    }
}

// MARK: - OnionHost Live Telegram Bot Runner (iOS)
final class OnionHostService: ObservableObject {
    static let shared = OnionHostService()

    @Published var isBotRunning = false
    @Published var botUsername = ""
    @Published var logs: [String] = []

    private var botTask: Task<Void, Never>?

    private init() {
        log("OnionHost iOS готов к работе.")
    }

    func log(_ msg: String) {
        let df = DateFormatter()
        df.dateFormat = "HH:mm:ss"
        let line = "[\(df.string(from: Date()))] \(msg)"
        DispatchQueue.main.async {
            self.logs.append(line)
            if self.logs.count > 100 { self.logs.removeFirst(self.logs.count - 100) }
        }
    }

    func clearLogs() {
        DispatchQueue.main.async { self.logs.removeAll() }
        log("Консоль очищена.")
    }

    func verifyToken(_ token: String) {
        let clean = token.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else {
            log("Ошибка: введите токен от @BotFather.")
            return
        }
        log("Проверка токена через api.telegram.org/getMe...")
        Task {
            do {
                let res = try await tgCall(token: clean, method: "getMe")
                if let ok = res["ok"] as? Bool, ok, let r = res["result"] as? [String: Any] {
                    let u = r["username"] as? String ?? "bot"
                    await MainActor.run { self.botUsername = "@\(u)" }
                    log("Успешно! Бот авторизован: @\(u)")
                } else {
                    log("Ошибка токена: \(res["description"] as? String ?? "отказ")")
                }
            } catch {
                log("Сбой проверки: \(error.localizedDescription)")
            }
        }
    }

    func startBot(token: String, code: String) {
        let clean = token.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else {
            log("Ошибка: укажите токен бота.")
            return
        }
        stopBot()
        let rules = parseRules(code)
        DispatchQueue.main.async { self.isBotRunning = true }
        log("Запуск бота (\(rules.count) команд)...")

        botTask = Task.detached(priority: .utility) { [weak self] in
            guard let self else { return }
            var offset = 0
            do {
                let me = try await self.tgCall(token: clean, method: "getMe")
                if let ok = me["ok"] as? Bool, ok, let r = me["result"] as? [String: Any] {
                    let u = r["username"] as? String ?? "bot"
                    await MainActor.run { self.botUsername = "@\(u)" }
                    self.log("Бот @\(u) онлайн! Ожидание /getUpdates...")
                } else {
                    self.log("Неверный токен бота.")
                    await MainActor.run { self.isBotRunning = false }
                    return
                }

                while !Task.isCancelled {
                    if let upd = try? await self.tgCall(token: clean, method: "getUpdates?timeout=15&offset=\(offset)"),
                       let list = upd["result"] as? [[String: Any]] {
                        for u in list {
                            if let uid = u["update_id"] as? Int { offset = max(offset, uid + 1) }
                            guard let msg = u["message"] as? [String: Any],
                                  let chat = msg["chat"] as? [String: Any],
                                  let chatId = chat["id"] as? Int64 else { continue }
                            let text = (msg["text"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                            let cmd = text.split(separator: " ").first.map { String($0).lowercased() } ?? ""
                            let reply = rules[cmd] ?? (text == "/help" ? "Команды: \(rules.keys.sorted().joined(separator: ", "))" : "onionGram OnionHost получил: \(text)")
                            self.log("<- \(text)")
                            _ = try? await self.tgCall(token: clean, method: "sendMessage", params: ["chat_id": "\(chatId)", "text": reply])
                            self.log("-> \(reply)")
                        }
                    } else {
                        try? await Task.sleep(nanoseconds: 2_500_000_000)
                    }
                }
            } catch {
                self.log("Ошибка бота: \(error.localizedDescription)")
            }
            await MainActor.run { self.isBotRunning = false }
            self.log("Бот остановлен.")
        }
    }

    func stopBot() {
        botTask?.cancel()
        botTask = nil
        DispatchQueue.main.async { self.isBotRunning = false }
    }

    private func parseRules(_ code: String) -> [String: String] {
        var map: [String: String] = [:]
        for line in code.components(separatedBy: .newlines) {
            let s = line.trimmingCharacters(in: .whitespaces)
            if s.hasPrefix("/"), let eq = s.firstIndex(of: "=") {
                let k = s[..<eq].trimmingCharacters(in: .whitespaces).lowercased()
                let v = s[s.index(after: eq)...].trimmingCharacters(in: .whitespaces)
                if !k.isEmpty, !v.isEmpty { map[k] = v }
            }
        }
        if map["/start"] == nil { map["/start"] = "Привет! Бот работает на onionGram iOS 2.0.0." }
        return map
    }

    private func tgCall(token: String, method: String, params: [String: String]? = nil) async throws -> [String: Any] {
        guard let url = URL(string: "https://api.telegram.org/bot\(token)/\(method)") else { return [:] }
        var req = URLRequest(url: url, timeoutInterval: 22)
        if let params {
            req.httpMethod = "POST"
            req.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
            let body = params.map { k, v in
                "\(k)=\(v.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? v)"
            }.joined(separator: "&")
            req.httpBody = body.data(using: .utf8)
        }
        let (data, _) = try await URLSession.shared.data(for: req)
        return (try? JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
    }
}

enum SecretGenerator {
    static func password(length: Int = 20) -> String {
        let chars = Array("ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%^&*-_")
        return String((0..<length).map { _ in chars.randomElement()! })
    }
    static func alias() -> String {
        let a = ["Silent", "Shadow", "Phantom", "Velvet", "Frost", "Lunar", "Cipher", "Stealth", "Orbit"]
        let b = ["Relay", "Node", "Packet", "Ghost", "Spark", "Beacon", "Vortex", "Proxy"]
        return "\(a.randomElement()!)_\(b.randomElement()!)_\(Int.random(in: 100...999))"
    }
}
