import CryptoKit
import Foundation
import Network
import SwiftUI

struct RelayNode: Identifiable, Equatable {
    let id = UUID()
    let host: String
    let port: UInt16
    let secret: String
    let domain: String
    var pingMs: Int
}

struct RealPingReport {
    let ok: Bool
    let tcpMs: Int
    let tlsMs: Int
    let jitterMs: Int
    let okSamples: Int
    let totalSamples: Int
    let lossPct: Int
    let verdict: String
    let summary: String
}

/// Native iOS onionRouter Engine (Fake-TLS Curve25519 + HMAC-SHA256 + Local 127.0.0.1 Bridge + Watchdog)
final class OnionRouterEngine: ObservableObject {
    static let shared = OnionRouterEngine()

    @Published var isRunning: Bool = false
    @Published var isBusy: Bool = false
    @Published var isPinging: Bool = false
    @Published var statusText: String = "Готов к запуску"
    @Published var localPort: UInt16 = 8443
    @Published var activeNode: RelayNode? = nil
    @Published var verifiedPool: [RelayNode] = []
    @Published var poolIndex: Int = 0
    @Published var activeConnections: Int = 0
    @Published var totalBytes: Int64 = 0
    @Published var logs: [String] = []
    @Published var lastPingReport: RealPingReport? = nil

    private let queue = DispatchQueue(label: "com.oniongram.router", qos: .userInitiated, attributes: .concurrent)
    private let stateLock = NSLock()
    private var listener: NWListener?
    private var watchdogTimer: Timer?
    private var watchdogFailCount = 0

    private let feeds = [
        "https://cdn.jsdelivr.net/gh/ALIILAPRO/MTProtoProxy@main/mtproto.txt",
        "https://cdn.jsdelivr.net/gh/SoliSpirit/mtproto@master/all_proxies.txt",
        "https://raw.githubusercontent.com/ALIILAPRO/MTProtoProxy/main/mtproto.txt",
    ]

    private let fallbackSeeds: [(String, UInt16, String)] = [
        ("freeconnect.lol", 443, "eeec15a78c3842e866c302c8526175a68c7975672d6c696e6b2e7275"),
        ("top.fastprx.top", 443, "ee2eaa3efe26957df17447871a78aa19b0786170692e6f7a6f6e2e7275"),
        ("apple.brenktech.com", 8443, "ee4221a81a2d7e2b542772a118adcd18e96170706c652e6272656e6b746563682e636f6d"),
        ("reed.valencaroast.com", 8443, "ee16c9da495be8fdc1a3b862cca8acd887726565642e76616c656e6361726f6173742e636f6d"),
    ]

    private init() {
        appendLog("onionRouter iOS 2.0.0 инициализирован (Fake-TLS + Anti-DPI)")
    }

    var tgProxyLink: String {
        guard let n = activeNode else { return "" }
        if isRunning {
            return "tg://proxy?server=127.0.0.1&port=\(localPort)&secret=\(n.secret)"
        }
        return "tg://proxy?server=\(n.host)&port=\(n.port)&secret=\(n.secret)"
    }

    var directTgProxyLink: String {
        guard let n = activeNode else { return "" }
        return "tg://proxy?server=\(n.host)&port=\(n.port)&secret=\(n.secret)"
    }

    func appendLog(_ msg: String) {
        let df = DateFormatter()
        df.dateFormat = "HH:mm:ss"
        let line = "[\(df.string(from: Date()))] \(msg)"
        DispatchQueue.main.async {
            self.logs.append(line)
            if self.logs.count > 60 { self.logs.removeFirst(self.logs.count - 60) }
        }
    }

    func clearLogs() {
        DispatchQueue.main.async {
            self.logs.removeAll()
        }
        appendLog("Журнал очищен")
    }

    func diagnosticsReport() -> String {
        let n = activeNode
        let cfg = OnionConfigStore.shared
        return """
        === onionRouter Diagnostics (onionGram iOS 2.0.0) ===
        Status: \(statusText)
        Local: 127.0.0.1:\(localPort) | Active: \(n != nil ? "\(n!.host):\(n!.port) SNI=\(n!.domain) \(n!.pingMs)ms" : "none")
        Pool: \(verifiedPool.count) | Conns: \(activeConnections) | Traffic: \(String(format: "%.1f KB", Double(totalBytes) / 1024.0))
        DPI: \(cfg.routerDpiMode) | HMAC: \(cfg.routerStrictHmac) | Failover: \(cfg.routerAutoFailover) | Prefer443: \(cfg.routerPrefer443)
        --- Logs ---
        \(logs.joined(separator: "\n"))
        """
    }

    // MARK: - Public Controls (On / Off / Restart / Switch / Rescan / Benchmark / Real Ping)

    func start(port: Int? = nil) {
        if isBusy { return }
        let targetPort = UInt16(clamping: port ?? OnionConfigStore.shared.routerLocalPort)
        DispatchQueue.main.async {
            self.isBusy = true
            self.statusText = "Поиск и HMAC-проверка Fake-TLS узлов..."
        }
        appendLog("Запуск onionRouter (порт \(targetPort), DPI=\(OnionConfigStore.shared.routerDpiMode))...")

        Task.detached(priority: .userInitiated) { [weak self] in
            guard let self else { return }
            let found = await self.discoverAndVerifyNodes()
            guard let best = found.first else {
                self.appendLog("Ошибка: рабочие Fake-TLS узлы не найдены")
                await MainActor.run {
                    self.isBusy = false
                    self.statusText = "Узлы не найдены (проверьте интернет)"
                }
                return
            }

            let boundPort = self.startLocalListener(preferred: targetPort)
            await MainActor.run {
                self.verifiedPool = found
                self.poolIndex = 0
                self.activeNode = best
                self.localPort = boundPort ?? targetPort
                self.isRunning = boundPort != nil
                self.isBusy = false
                if boundPort != nil {
                    self.statusText = "Активен • 127.0.0.1:\(self.localPort) -> \(best.host) (\(best.pingMs) мс)"
                    self.startWatchdog()
                } else {
                    self.statusText = "Не удалось открыть порт \(targetPort)"
                }
            }
            self.appendLog("onionRouter активен: 127.0.0.1:\(boundPort ?? targetPort) -> \(best.host):\(best.port) (SNI: \(best.domain), \(best.pingMs) мс, пул \(found.count))")
        }
    }

    func stop() {
        watchdogTimer?.invalidate()
        watchdogTimer = nil
        listener?.cancel()
        listener = nil
        DispatchQueue.main.async {
            self.isRunning = false
            self.activeConnections = 0
            self.statusText = "Остановлен"
        }
        appendLog("onionRouter остановлен")
    }

    func restart(port: Int? = nil) {
        appendLog("Перезапуск onionRouter (сброс сокетов и обновление пула)...")
        stop()
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.2) {
            self.start(port: port)
        }
    }

    func selectNode(at index: Int) {
        guard index >= 0, index < verifiedPool.count else { return }
        let chosen = verifiedPool[index]
        poolIndex = index
        activeNode = chosen
        if !isRunning {
            let p = startLocalListener(preferred: UInt16(clamping: OnionConfigStore.shared.routerLocalPort))
            if let p {
                localPort = p
                isRunning = true
                startWatchdog()
            }
        }
        statusText = "Активен • 127.0.0.1:\(localPort) -> \(chosen.host) (\(chosen.pingMs) мс)"
        appendLog("Выбран узел #\(index + 1): \(chosen.host):\(chosen.port) (SNI: \(chosen.domain), \(chosen.pingMs) мс)")
    }

    func switchNextNode() {
        if !isRunning || verifiedPool.count <= 1 {
            start()
            return
        }
        selectNode(at: (poolIndex + 1) % verifiedPool.count)
    }

    func rescanPool() {
        if isBusy { return }
        DispatchQueue.main.async { self.isBusy = true }
        appendLog("Пересканирование CDN-зеркал и HMAC-проверка...")
        Task.detached(priority: .userInitiated) { [weak self] in
            guard let self else { return }
            let found = await self.discoverAndVerifyNodes()
            await MainActor.run {
                self.isBusy = false
                if let best = found.first {
                    self.verifiedPool = found
                    self.poolIndex = 0
                    self.activeNode = best
                    if self.isRunning {
                        self.statusText = "Активен • 127.0.0.1:\(self.localPort) -> \(best.host) (\(best.pingMs) мс)"
                    }
                    self.appendLog("Пул обновлён: \(found.count) узлов (лучший \(best.host) • \(best.pingMs) мс)")
                } else {
                    self.appendLog("Пересканирование: узлы не найдены")
                }
            }
        }
    }

    func realPingCheck() {
        if isPinging { return }
        guard let target = activeNode ?? verifiedPool.first else {
            lastPingReport = RealPingReport(ok: false, tcpMs: 0, tlsMs: 0, jitterMs: 0, okSamples: 0, totalSamples: 3, lossPct: 100, verdict: "Нет узла", summary: "Сначала нажмите «Вкл» для подбора узла")
            return
        }
        DispatchQueue.main.async { self.isPinging = true }
        appendLog("Реальная проверка пинга (3x): \(target.host):\(target.port) (SNI: \(target.domain))...")

        Task.detached(priority: .userInitiated) { [weak self] in
            guard let self else { return }
            let total = 3
            var tcpSamples: [Int] = []
            var tlsSamples: [Int] = []
            let dpiMode = OnionConfigStore.shared.routerDpiMode
            let strict = OnionConfigStore.shared.routerStrictHmac

            for _ in 0..<total {
                if let res = await self.probeFakeTLS(host: target.host, port: target.port, secret: target.secret, dpiMode: dpiMode, strictHmac: strict) {
                    tcpSamples.append(res.tcpMs)
                    tlsSamples.append(res.tlsMs)
                }
            }

            let okCnt = tlsSamples.count
            let lossPct = Int(round(Double(total - okCnt) / Double(total) * 100.0))
            let report: RealPingReport
            if okCnt == 0 {
                report = RealPingReport(ok: false, tcpMs: 0, tlsMs: 0, jitterMs: 0, okSamples: 0, totalSamples: total, lossPct: 100, verdict: "Узел недоступен", summary: "Узел недоступен • Потери: 100% (0/\(total))")
                self.appendLog("Пинг-тест ПРОВАЛЕН: \(target.host) (0/\(total))")
            } else {
                let avgTcp = max(1, tcpSamples.reduce(0, +) / okCnt)
                let avgTls = max(avgTcp, tlsSamples.reduce(0, +) / okCnt)
                let minTls = tlsSamples.min() ?? avgTls
                let maxTls = tlsSamples.max() ?? avgTls
                let jitter = max(0, maxTls - minTls)
                let verdict = (lossPct == 0 && avgTls <= 250) ? "Отлично" : (lossPct == 0 && avgTls <= 550 ? "Стабильно" : (lossPct == 0 ? "Высокий пинг" : "Нестабильно"))
                let summary = "\(verdict) • TCP: \(avgTcp) мс • Fake-TLS: \(avgTls) мс • Джиттер: \(jitter) мс • Потери: \(lossPct)% (\(okCnt)/\(total))"
                report = RealPingReport(ok: true, tcpMs: avgTcp, tlsMs: avgTls, jitterMs: jitter, okSamples: okCnt, totalSamples: total, lossPct: lossPct, verdict: verdict, summary: summary)
                self.appendLog("Пинг \(target.host): \(summary)")
            }

            await MainActor.run {
                self.isPinging = false
                self.lastPingReport = report
                if report.ok, var cur = self.activeNode, cur.host == target.host, cur.port == target.port {
                    cur.pingMs = report.tlsMs
                    self.activeNode = cur
                    if self.poolIndex < self.verifiedPool.count {
                        self.verifiedPool[self.poolIndex].pingMs = report.tlsMs
                    }
                    if self.isRunning {
                        self.statusText = "Активен • 127.0.0.1:\(self.localPort) -> \(cur.host) (\(cur.pingMs) мс)"
                    }
                }
            }
        }
    }

    func importCustomProxy(_ raw: String, completion: @escaping (Bool, String) -> Void) {
        guard let parsed = Self.parseProxyLink(raw) else {
            completion(false, "Неверный формат ссылки tg://proxy")
            return
        }
        guard let (_, domain) = Self.parseEESecret(parsed.secret) else {
            completion(false, "Поддерживаются Fake-TLS секреты формата ee...")
            return
        }
        appendLog("Проверка пользовательского узла \(parsed.host):\(parsed.port)...")
        Task.detached(priority: .userInitiated) { [weak self] in
            guard let self else { return }
            let res = await self.probeFakeTLS(host: parsed.host, port: parsed.port, secret: parsed.secret, dpiMode: OnionConfigStore.shared.routerDpiMode, strictHmac: OnionConfigStore.shared.routerStrictHmac)
            await MainActor.run {
                guard let res else {
                    self.appendLog("Узел \(parsed.host):\(parsed.port) не прошёл проверку")
                    completion(false, "Узел недоступен или не прошёл HMAC")
                    return
                }
                let node = RelayNode(host: parsed.host, port: parsed.port, secret: parsed.secret, domain: domain, pingMs: res.tlsMs)
                self.verifiedPool.removeAll { $0.host == node.host && $0.port == node.port }
                self.verifiedPool.insert(node, at: 0)
                self.selectNode(at: 0)
                completion(true, "Узел подключён: \(node.host) (\(res.tlsMs) мс)")
            }
        }
    }

    // MARK: - Watchdog

    private func startWatchdog() {
        watchdogTimer?.invalidate()
        watchdogFailCount = 0
        watchdogTimer = Timer.scheduledTimer(withTimeInterval: 45.0, repeats: true) { [weak self] _ in
            guard let self, self.isRunning, OnionConfigStore.shared.routerAutoFailover, let cur = self.activeNode else { return }
            Task.detached(priority: .utility) {
                let ok = await self.probeFakeTLS(host: cur.host, port: cur.port, secret: cur.secret, dpiMode: OnionConfigStore.shared.routerDpiMode, strictHmac: OnionConfigStore.shared.routerStrictHmac) != nil
                await MainActor.run {
                    if ok {
                        self.watchdogFailCount = 0
                    } else {
                        self.watchdogFailCount += 1
                        self.appendLog("Watchdog: узел \(cur.host) не ответил (\(self.watchdogFailCount)/2)")
                        if self.watchdogFailCount >= 2 {
                            self.watchdogFailCount = 0
                            self.appendLog("Watchdog: авто-переключение на резервный узел")
                            self.switchNextNode()
                        }
                    }
                }
            }
        }
    }

    // MARK: - Local 127.0.0.1 TCP Bridge (Network.framework)

    private func startLocalListener(preferred: UInt16) -> UInt16? {
        listener?.cancel()
        listener = nil
        let ports: [UInt16] = [preferred, 8444, 10888, 10889]
        for p in ports {
            guard let nwPort = NWEndpoint.Port(rawValue: p) else { continue }
            let params = NWParameters.tcp
            params.allowLocalEndpointReuse = true
            if let l = try? NWListener(using: params, on: nwPort) {
                l.newConnectionHandler = { [weak self] conn in
                    self?.handleLocalClient(conn)
                }
                l.start(queue: queue)
                listener = l
                return p
            }
        }
        return nil
    }

    private func handleLocalClient(_ client: NWConnection) {
        guard let target = activeNode else {
            client.cancel()
            return
        }
        let dpiMode = OnionConfigStore.shared.routerDpiMode
        let dpiEnabled = OnionConfigStore.shared.dpiBypass
        DispatchQueue.main.async { self.activeConnections += 1 }

        let tcpOpts = NWProtocolTCP.Options()
        tcpOpts.noDelay = OnionConfigStore.shared.routerTcpNoDelay
        tcpOpts.enableKeepalive = true
        let params = NWParameters(tls: nil, tcp: tcpOpts)
        let upstream = NWConnection(host: NWEndpoint.Host(target.host), port: NWEndpoint.Port(rawValue: target.port)!, using: params)

        client.start(queue: queue)
        upstream.start(queue: queue)

        var firstPacket = true
        func pumpClientToUp() {
            client.receive(minimumIncompleteLength: 1, maximumLength: 16384) { [weak self] data, _, isComplete, err in
                if let data, !data.isEmpty {
                    if firstPacket && dpiEnabled && dpiMode != "off" && data.count > 16 {
                        firstPacket = false
                        // Safe 5-byte TLS record header boundary split (5+11 or 5+3+6)
                        if dpiMode == "aggressive" {
                            upstream.send(content: data.prefix(5), completion: .idempotent)
                            upstream.send(content: data.subdata(in: 5..<8), completion: .idempotent)
                            upstream.send(content: data.subdata(in: 8..<14), completion: .idempotent)
                            upstream.send(content: data.dropFirst(14), completion: .idempotent)
                        } else {
                            upstream.send(content: data.prefix(5), completion: .idempotent)
                            upstream.send(content: data.subdata(in: 5..<16), completion: .idempotent)
                            upstream.send(content: data.dropFirst(16), completion: .idempotent)
                        }
                    } else {
                        firstPacket = false
                        upstream.send(content: data, completion: .idempotent)
                    }
                    DispatchQueue.main.async { self?.totalBytes += Int64(data.count) }
                }
                if isComplete || err != nil {
                    upstream.cancel()
                    client.cancel()
                    DispatchQueue.main.async { self?.activeConnections = max(0, (self?.activeConnections ?? 1) - 1) }
                } else {
                    pumpClientToUp()
                }
            }
        }

        func pumpUpToClient() {
            upstream.receive(minimumIncompleteLength: 1, maximumLength: 16384) { [weak self] data, _, isComplete, err in
                if let data, !data.isEmpty {
                    client.send(content: data, completion: .idempotent)
                    DispatchQueue.main.async { self?.totalBytes += Int64(data.count) }
                }
                if isComplete || err != nil {
                    client.cancel()
                    upstream.cancel()
                } else {
                    pumpUpToClient()
                }
            }
        }

        pumpClientToUp()
        pumpUpToClient()
    }

    // MARK: - Discovery & Cryptographic Fake-TLS Verification

    private func discoverAndVerifyNodes() async -> [RelayNode] {
        var candidates: [(String, UInt16, String, String)] = []
        var seen = Set<String>()

        for (h, p, s) in fallbackSeeds {
            if let (_, dom) = Self.parseEESecret(s), seen.insert("\(h):\(p)").inserted {
                candidates.append((h, p, s, dom))
            }
        }

        let cfg = URLSessionConfiguration.ephemeral
        cfg.timeoutIntervalForRequest = 4.5
        let session = URLSession(configuration: cfg)
        let regex = try? NSRegularExpression(pattern: "server=([^&\\s\"'<>]+)&port=(\\d+)&secret=([0-9a-fA-F]{36,160})")

        for feed in feeds {
            if candidates.count >= 60 { break }
            guard let url = URL(string: feed) else { continue }
            if let (data, _) = try? await session.data(from: url),
               let text = String(data: data, encoding: .utf8),
               let regex {
                let ns = text as NSString
                let matches = regex.matches(in: text, range: NSRange(location: 0, length: ns.length))
                for m in matches {
                    let h = ns.substring(with: m.range(at: 1))
                    let pStr = ns.substring(with: m.range(at: 2))
                    let sec = ns.substring(with: m.range(at: 3))
                    if let p = UInt16(pStr), sec.lowercased().hasPrefix("ee"),
                       let (_, dom) = Self.parseEESecret(sec),
                       seen.insert("\(h):\(p)").inserted {
                        candidates.append((h, p, sec, dom))
                        if candidates.count >= 64 { break }
                    }
                }
            }
        }

        let dpiMode = OnionConfigStore.shared.routerDpiMode
        let strict = OnionConfigStore.shared.routerStrictHmac
        let prefer443 = OnionConfigStore.shared.routerPrefer443

        var verified: [RelayNode] = []
        await withTaskGroup(of: RelayNode?.self) { group in
            for (h, p, sec, dom) in candidates.prefix(40) {
                group.addTask {
                    if let r = await self.probeFakeTLS(host: h, port: p, secret: sec, dpiMode: dpiMode, strictHmac: strict) {
                        return RelayNode(host: h, port: p, secret: sec, domain: dom, pingMs: r.tlsMs)
                    }
                    return nil
                }
            }
            for await item in group {
                if let node = item {
                    verified.append(node)
                    if verified.count >= 12 {
                        group.cancelAll()
                        break
                    }
                }
            }
        }

        verified.sort { a, b in
            if prefer443 && (a.port == 443) != (b.port == 443) {
                return a.port == 443
            }
            return a.pingMs < b.pingMs
        }
        return verified
    }

    private func probeFakeTLS(host: String, port: UInt16, secret: String, dpiMode: String, strictHmac: Bool) async -> (tcpMs: Int, tlsMs: Int)? {
        guard let (sec16, domain) = Self.parseEESecret(secret),
              let nwPort = NWEndpoint.Port(rawValue: port) else { return nil }

        let t0 = DispatchTime.now().uptimeNanoseconds
        let tcp = NWProtocolTCP.Options()
        tcp.noDelay = true
        tcp.connectionTimeout = 3
        let conn = NWConnection(host: NWEndpoint.Host(host), port: nwPort, using: NWParameters(tls: nil, tcp: tcp))

        return await withCheckedContinuation { cont in
            var finished = false
            let finish: ((tcpMs: Int, tlsMs: Int)?) -> Void = { val in
                self.stateLock.lock()
                defer { self.stateLock.unlock() }
                if finished { return }
                finished = true
                conn.cancel()
                cont.resume(returning: val)
            }

            queue.asyncAfter(deadline: .now() + 3.2) { finish(nil) }

            conn.stateUpdateHandler = { state in
                switch state {
                case .ready:
                    let tcpMs = max(1, Int((DispatchTime.now().uptimeNanoseconds - t0) / 1_000_000))
                    if !strictHmac {
                        finish((tcpMs, tcpMs))
                        return
                    }
                    let (hello, crand) = Self.buildFakeTLSClientHello(secret16: sec16, domain: domain)
                    if dpiMode == "standard" && hello.count > 16 {
                        conn.send(content: hello.prefix(5), completion: .idempotent)
                        conn.send(content: hello.subdata(in: 5..<16), completion: .idempotent)
                        conn.send(content: hello.dropFirst(16), completion: .idempotent)
                    } else if dpiMode == "aggressive" && hello.count > 16 {
                        conn.send(content: hello.prefix(5), completion: .idempotent)
                        conn.send(content: hello.subdata(in: 5..<8), completion: .idempotent)
                        conn.send(content: hello.subdata(in: 8..<14), completion: .idempotent)
                        conn.send(content: hello.dropFirst(14), completion: .idempotent)
                    } else {
                        conn.send(content: hello, completion: .idempotent)
                    }

                    // Read ServerHello + CCS + AppData and verify HMAC-SHA256
                    var acc = Data()
                    func readMore() {
                        conn.receive(minimumIncompleteLength: 1, maximumLength: 8192) { data, _, _, err in
                            if let data { acc.append(data) }
                            if Self.hasThreeTLSRecords(acc) {
                                let ok = Self.verifyServerHelloHMAC(records: acc, secret16: sec16, clientRandom: crand)
                                let tlsMs = max(tcpMs, Int((DispatchTime.now().uptimeNanoseconds - t0) / 1_000_000))
                                finish(ok ? (tcpMs, tlsMs) : nil)
                                return
                            }
                            if err != nil || acc.count > 32768 {
                                finish(nil)
                                return
                            }
                            readMore()
                        }
                    }
                    readMore()
                case .failed, .cancelled:
                    finish(nil)
                default:
                    break
                }
            }
            conn.start(queue: queue)
        }
    }

    // MARK: - Fake-TLS Protocol Helpers (CryptoKit X25519 + HMAC-SHA256)

    static func parseEESecret(_ hex: String) -> (Data, String)? {
        guard let raw = Data(hexString: hex), raw.count >= 18, raw[0] == 0xEE else { return nil }
        let sec16 = raw.subdata(in: 1..<17)
        let dom = String(data: raw.dropFirst(17), encoding: .ascii)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        guard !dom.isEmpty, dom.contains(".") else { return nil }
        return (sec16, dom)
    }

    static func parseProxyLink(_ raw: String) -> (host: String, port: UInt16, secret: String)? {
        let s = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let comps = URLComponents(string: s), let items = comps.queryItems else { return nil }
        let map = Dictionary(uniqueKeysWithValues: items.compactMap { it in it.value.map { (it.name, $0) } })
        guard let h = map["server"], let pStr = map["port"], let p = UInt16(pStr), let sec = map["secret"] else { return nil }
        return (h, p, sec)
    }

    static func buildFakeTLSClientHello(secret16: Data, domain: String) -> (Data, Data) {
        let sniBytes = Data(domain.utf8)
        var sniEntry = Data([0x00]) + UInt16(sniBytes.count).bigEndianData + sniBytes
        let sniList = UInt16(sniEntry.count).bigEndianData + sniEntry
        let extSNI = UInt16(0x0000).bigEndianData + UInt16(sniList.count).bigEndianData + sniList

        let pub = Curve25519.KeyAgreement.PrivateKey().publicKey.rawRepresentation
        let ksEntry = UInt16(0x001D).bigEndianData + UInt16(pub.count).bigEndianData + pub
        let ksBody = UInt16(ksEntry.count).bigEndianData + ksEntry
        let extKS = UInt16(0x0033).bigEndianData + UInt16(ksBody.count).bigEndianData + ksBody

        let extSV = Data([0x00, 0x2B, 0x00, 0x05, 0x04, 0x03, 0x04, 0x03, 0x03])
        let extSG = Data([0x00, 0x0A, 0x00, 0x06, 0x00, 0x04, 0x00, 0x1D, 0x00, 0x17])
        let extEC = Data([0x00, 0x0B, 0x00, 0x02, 0x01, 0x00])
        let extSA = Data([0x00, 0x0D, 0x00, 0x0E, 0x00, 0x0C, 0x04, 0x03, 0x08, 0x04, 0x04, 0x01, 0x05, 0x03, 0x08, 0x05, 0x05, 0x01])
        let extALPN = Data([0x00, 0x10, 0x00, 0x0E, 0x00, 0x0C, 0x02, 0x68, 0x32, 0x08, 0x68, 0x74, 0x74, 0x70, 0x2F, 0x31, 0x2E, 0x31])
        let extPSK = Data([0x00, 0x2D, 0x00, 0x02, 0x01, 0x01])
        let extReneg = Data([0xFF, 0x01, 0x00, 0x01, 0x00])
        let extEMS = Data([0x00, 0x17, 0x00, 0x00])

        let extsCore = extSNI + extEMS + extReneg + extSG + extEC + extALPN + extSA + extPSK + extSV + extKS
        let ciphers = Data([0x13, 0x01, 0x13, 0x02, 0x13, 0x03, 0xC0, 0x2B, 0xC0, 0x2F, 0xCC, 0xA9, 0xCC, 0xA8, 0xC0, 0x13, 0xC0, 0x14])
        var sessId = Data(count: 32)
        for i in 0..<32 { sessId[i] = UInt8.random(in: 0...255) }

        var prefix = Data([0x03, 0x03])
        prefix.append(Data(count: 32))
        prefix.append(UInt8(sessId.count))
        prefix.append(sessId)
        prefix.append(UInt16(ciphers.count).bigEndianData)
        prefix.append(ciphers)
        prefix.append(Data([0x01, 0x00]))

        let used = 4 + prefix.count + 2 + extsCore.count
        let padLen = max(0, 512 - used - 4)
        let extPad = UInt16(0x0015).bigEndianData + UInt16(padLen).bigEndianData + Data(count: padLen)
        let exts = extsCore + extPad

        let hsPayload = prefix + UInt16(exts.count).bigEndianData + exts
        var hs = Data([0x01, UInt8((hsPayload.count >> 16) & 0xFF), UInt8((hsPayload.count >> 8) & 0xFF), UInt8(hsPayload.count & 0xFF)])
        hs.append(hsPayload)

        var packet = Data([0x16, 0x03, 0x01]) + UInt16(hs.count).bigEndianData + hs
        var mac = Data(HMAC<SHA256>.authenticationCode(for: packet, using: SymmetricKey(data: secret16)))
        var ts = UInt32(Date().timeIntervalSince1970).littleEndian
        withUnsafeBytes(of: &ts) { buf in
            for i in 0..<4 { mac[28 + i] ^= buf[i] }
        }
        packet.replaceSubrange(11..<43, with: mac)
        return (packet, mac)
    }

    static func hasThreeTLSRecords(_ data: Data) -> Bool {
        var off = 0
        let expected: [UInt8] = [0x16, 0x14, 0x17]
        for exp in expected {
            if off + 5 > data.count { return false }
            if data[off] != exp { return false }
            let rlen = (Int(data[off + 3]) << 8) | Int(data[off + 4])
            off += 5 + rlen
            if off > data.count { return false }
        }
        return true
    }

    static func verifyServerHelloHMAC(records: Data, secret16: Data, clientRandom: Data) -> Bool {
        var off = 0
        for _ in 0..<3 {
            if off + 5 > records.count { return false }
            let rlen = (Int(records[off + 3]) << 8) | Int(records[off + 4])
            off += 5 + rlen
        }
        guard off >= 43, off <= records.count else { return false }
        let slice = records.prefix(off)
        let serverRand = slice.subdata(in: 11..<43)
        var zeroed = Data(slice)
        zeroed.replaceSubrange(11..<43, with: Data(count: 32))
        let expected = Data(HMAC<SHA256>.authenticationCode(for: clientRandom + zeroed, using: SymmetricKey(data: secret16)))
        return serverRand == expected
    }
}

private extension UInt16 {
    var bigEndianData: Data {
        var v = self.bigEndian
        return Data(bytes: &v, count: 2)
    }
}

private extension Data {
    init?(hexString: String) {
        let s = hexString.trimmingCharacters(in: .whitespacesAndNewlines)
        guard s.count % 2 == 0 else { return nil }
        var out = Data(capacity: s.count / 2)
        var idx = s.startIndex
        while idx < s.endIndex {
            let next = s.index(idx, offsetBy: 2)
            guard let byte = UInt8(s[idx..<next], radix: 16) else { return nil }
            out.append(byte)
            idx = next
        }
        self = out
    }
}
