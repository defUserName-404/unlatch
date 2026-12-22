import Foundation
import UnlatchCore
import os

/// The Mac's half of an unlock: says when the Mac locks or unlocks, and answers the phone's question.
@MainActor
final class UnlockFlow {
    /// From the screen turning on until the password field accepts keys.
    private static let wakeSeconds = 1.5

    private let log = Logger(subsystem: "com.defusername.unlatch.mac", category: "flow")
    private let link: PhoneLink
    private let code: String?
    private var announced: Bool?
    /// Nil until the phone has said it on this connection. Not signed: only for what the menu shows and
    /// for looking for an update.
    private(set) var phoneVersion: Version?
    var onPhoneVersion: (Version) -> Void = { _ in }

    init(link: PhoneLink, code: String?) {
        self.link = link
        self.code = code
    }

    func start() {
        link.onOpen = { [weak self] in
            self?.announced = nil
            self?.phoneVersion = nil
        }
        link.onLine = { [weak self] in self?.received($0) }
    }

    /// Call regularly. Sends the lock state only when it changed, or when the phone has just connected.
    func reportState() {
        let locked = MacState.isLocked()
        guard link.isOpen, announced != locked else { return }
        // Just connected. Before the state: hearing "unlocked" is when the phone looks for updates.
        if announced == nil, let version = Updater.current, !version.isDevelopment { link.send(Wire.version(version)) }
        announced = locked
        let message = Wire.state(locked: locked)
        log.notice("Told the phone: \(message, privacy: .public)")
        link.send(message)
    }

    private func received(_ line: String) {
        if let version = Wire.phoneVersion(line) {
            phoneVersion = version
            onPhoneVersion(version)
        }
        // The phone got a fingerprint and is about to type: turn the screen on, then answer.
        guard let nonce = Wire.checkNonce(line) else { return }
        let wait = MacState.isLocked() && MacState.isScreenOff() ? Self.wakeSeconds : 0
        if MacState.isLocked() { MacState.wakeScreen() }
        DispatchQueue.main.asyncAfter(deadline: .now() + wait) { [weak self] in self?.answer(nonce) }
    }

    private func answer(_ nonce: String) {
        guard let code else { return }
        let locked = MacState.isLocked()
        log.notice("Phone asked; answered \(locked ? "locked" : "unlocked", privacy: .public)")
        link.send(Wire.reply(nonce: nonce, locked: locked, code: code))
    }
}
