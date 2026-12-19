import Foundation
import UnlatchCore
import Security

/// Keeps the link code in the login keychain. Read once at launch, because the keychain may refuse
/// reads while the screen is locked.
enum LinkCodeStore {
    private static let item: [CFString: Any] = [
        kSecClass: kSecClassGenericPassword,
        kSecAttrService: "com.defusername.unlatch.mac",
        kSecAttrAccount: "link-code",
    ]

    static func loadOrCreate() -> String? {
        var query = item
        query[kSecReturnData] = true
        var found: CFTypeRef?
        switch SecItemCopyMatching(query as CFDictionary, &found) {
        case errSecSuccess: return (found as? Data).map { String(decoding: $0, as: UTF8.self) }
        case errSecItemNotFound: return create()
        default: return nil
        }
    }

    private static func create() -> String? {
        guard let code = LinkCode.generate() else { return nil }
        var new = item
        new[kSecValueData] = Data(code.utf8)
        return SecItemAdd(new as CFDictionary, nil) == errSecSuccess ? code : nil
    }
}
