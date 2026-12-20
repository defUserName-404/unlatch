import Foundation
import UnlatchCore

/// Keeps the link code in a file that only this user account can read.
///
/// Not in the keychain: macOS ties a keychain item to the exact build of an app that has no Apple
/// team, so every update would lose access to the code and break the link to the phone.
enum LinkCodeStore {
    private static let file = URL.applicationSupportDirectory.appending(path: "Unlatch/link-code")

    static func loadOrCreate() -> String? {
        if let saved = try? String(contentsOf: file, encoding: .utf8), saved.count == LinkCode.length { return saved }
        guard let code = LinkCode.generate() else { return nil }
        let files = FileManager.default
        do {
            try files.createDirectory(at: file.deletingLastPathComponent(), withIntermediateDirectories: true,
                                      attributes: [.posixPermissions: 0o700])
            try? files.removeItem(at: file)
            guard files.createFile(atPath: file.path, contents: Data(code.utf8), attributes: [.posixPermissions: 0o600])
            else { return nil }
            return code
        } catch {
            return nil
        }
    }
}
