import AppKit
import Security
import UnlatchCore
import os

/// Installs new releases from GitHub. Only an app signed with the same certificate is accepted, so a
/// changed download or a stolen GitHub account is not enough to replace this app.
@MainActor
final class Updater {
    enum Outcome {
        case upToDate, installing, development, busy, failed(String)
        /// The Mac was locked during the download. Installs after the next unlock.
        case waiting
    }

    private struct Problem: LocalizedError {
        let errorDescription: String?
        init(_ text: String) { errorDescription = text }
    }

    private static let everySeconds = 6 * 3600.0
    private static let retrySeconds = 600.0 // After a failed download. For example, no network yet after logging in.
    private let log = Logger(subsystem: "com.defusername.unlatch.mac", category: "update")
    private var nextCheck = Date.distantPast
    private var busy = false
    private var phoneVersionSeen: Version?
    /// The version being downloaded and installed right now.
    private(set) var installing: Version?
    var onInstalling: (Version) -> Void = { _ in }

    static var current: Version? {
        (Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String).flatMap(Version.init)
    }

    /// Call regularly. Does nothing while the Mac is locked, so an update never gets in the way of an unlock.
    func checkIfDue() {
        guard !busy, Date() >= nextCheck, !MacState.isLocked() else { return }
        Task { _ = await check() }
    }

    /// The phone says which version it is. If that is newer, looks without waiting for the next regular
    /// check. Once per version, so that a phone cannot keep this app busy.
    func phoneHas(_ version: Version) {
        guard let current = Self.current, !current.isDevelopment, version > current, version != phoneVersionSeen else { return }
        phoneVersionSeen = version
        nextCheck = .distantPast
    }

    func check() async -> Outcome {
        guard !busy else { return .busy }
        guard let current = Self.current, !current.isDevelopment else {
            nextCheck = .distantFuture
            return .development
        }
        busy = true
        defer {
            busy = false
            installing = nil
        }
        nextCheck = Date(timeIntervalSinceNow: Self.everySeconds)
        var downloaded = false
        do {
            guard let newest = Version(String(decoding: try await download("version.txt"), as: UTF8.self))
            else { throw Problem("GitHub sent something unexpected.") }
            guard newest > current else { return .upToDate }
            log.notice("Updating to \(newest.description, privacy: .public)")
            installing = newest
            onInstalling(newest)
            let zip = try await download("Unlatch-mac.zip")
            downloaded = true
            return try await install(zip: zip, version: newest)
        } catch {
            // The same download would fail the same way, so it waits for the next regular check.
            if !downloaded { nextCheck = Date(timeIntervalSinceNow: Self.retrySeconds) }
            log.error("Update failed: \(error.localizedDescription, privacy: .public)")
            return .failed(error.localizedDescription)
        }
    }

    private func download(_ name: String) async throws -> Data {
        guard let base = Bundle.main.object(forInfoDictionaryKey: "UpdateURL") as? String,
              let url = URL(string: "\(base)/\(name)"), url.scheme == "https"
        else { throw Problem("This app has no update address.") }
        let request = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 60)
        let (data, response) = try await URLSession.shared.data(for: request)
        guard (response as? HTTPURLResponse)?.statusCode == 200 else { throw Problem("GitHub did not send \(name).") }
        return data
    }

    private func install(zip: Data, version: Version) async throws -> Outcome {
        let app = Bundle.main.bundleURL
        let files = FileManager.default
        // On the same disk as the app, so that swapping them is a single step.
        let folder = try files.url(for: .itemReplacementDirectory, in: .userDomainMask, appropriateFor: app, create: true)
        defer { try? files.removeItem(at: folder) }
        // Not on the main thread, which has to answer the phone.
        let new = try await Task.detached { try Self.unpack(zip, version: version, in: folder) }.value
        guard !MacState.isLocked() else {
            nextCheck = .distantPast
            return .waiting
        }
        _ = try files.replaceItemAt(app, withItemAt: new)
        relaunch(app)
        return .installing
    }

    /// The new app, unpacked and checked.
    private nonisolated static func unpack(_ zip: Data, version: Version, in folder: URL) throws -> URL {
        let archive = folder.appending(path: "Unlatch.zip")
        try zip.write(to: archive)
        let unzip = try Process.run(URL(filePath: "/usr/bin/ditto"), arguments: ["-x", "-k", archive.path, folder.path])
        unzip.waitUntilExit()
        let new = folder.appending(path: "Unlatch.app")
        guard unzip.terminationStatus == 0, FileManager.default.fileExists(atPath: new.path) else { throw Problem("The download is damaged.") }
        try requireSameSigner(new)
        guard let found = Bundle(url: new)?.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String,
              Version(found) == version
        else { throw Problem("The download is a different version.") }
        return new
    }

    private nonisolated static func requireSameSigner(_ new: URL) throws {
        var me: SecCode?, mine: SecStaticCode?, rule: SecRequirement?, theirs: SecStaticCode?
        let flags = SecCSFlags(rawValue: kSecCSStrictValidate | kSecCSCheckAllArchitectures | kSecCSCheckNestedCode)
        guard SecCodeCopySelf([], &me) == errSecSuccess, let me,
              SecCodeCopyStaticCode(me, [], &mine) == errSecSuccess, let mine,
              SecCodeCopyDesignatedRequirement(mine, [], &rule) == errSecSuccess, let rule,
              SecStaticCodeCreateWithPath(new as CFURL, [], &theirs) == errSecSuccess, let theirs,
              SecStaticCodeCheckValidity(theirs, flags, rule) == errSecSuccess
        else { throw Problem("The download is not signed by the maker of this app.") }
    }

    /// Waits for this copy to quit, so that the new one can take over the Bluetooth service.
    private func relaunch(_ app: URL) {
        // macOS lists an app as running for a moment after it has quit, and then refuses to open it.
        let script = """
            while kill -0 \(ProcessInfo.processInfo.processIdentifier) 2>/dev/null; do sleep 0.2; done
            for _ in 1 2 3 4 5 6 7 8 9 10; do sleep 1; open "$0" && exit; done
            """
        _ = try? Process.run(URL(filePath: "/bin/sh"), arguments: ["-c", script, app.path])
        NSApp.terminate(nil)
    }
}
