import CryptoKit
import Foundation
import Security

/// The code typed once into the phone. Must match android/.../security/LinkCode.kt.
public enum LinkCode {
    private static let alphabet = Array("ABCDEFGHJKLMNPQRSTUVWXYZ23456789") // 32 letters, so no modulo bias
    private static let length = 16 // 80 random bits

    public static func generate() -> String? {
        var bytes = [UInt8](repeating: 0, count: length)
        guard SecRandomCopyBytes(kSecRandomDefault, length, &bytes) == errSecSuccess else { return nil }
        return String(bytes.map { alphabet[Int($0) % alphabet.count] })
    }

    public static func grouped(_ code: String) -> String {
        stride(from: 0, to: code.count, by: 4)
            .map { String(code.dropFirst($0).prefix(4)) }
            .joined(separator: "-")
    }

    /// What the QR picture contains. The prefix lets the phone ignore every other QR code.
    public static func qrText(_ code: String) -> String { "unlatch:\(code)" }

    public static func sign(nonce: String, locked: Bool, code: String) -> String {
        let key = SymmetricKey(data: SHA256.hash(data: Data("unlatch-key-v1|\(code)".utf8)))
        let text = "unlatch-reply-v1|\(nonce)|\(locked ? "LOCKED" : "UNLOCKED")"
        return HMAC<SHA256>.authenticationCode(for: Data(text.utf8), using: key)
            .map { String(format: "%02x", $0) }.joined()
    }
}
