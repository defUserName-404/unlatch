import XCTest
@testable import UnlatchCore

final class UnlatchCoreTests: XCTestCase {
    func testLinesSurviveChunking() {
        var b = LineBuffer()
        XCTAssertEqual(b.append(Data("CHE".utf8)), [])
        XCTAssertEqual(b.append(Data("CK a\nCHECK b\nCH".utf8)), ["CHECK a", "CHECK b"])
        XCTAssertEqual(b.append(Data("ECK c\n".utf8)), ["CHECK c"])
    }

    func testCheckParsing() {
        XCTAssertEqual(Wire.checkNonce("CHECK abc"), "abc")
        for bad in ["", "CHECK", "CHECK ", "check a", "CHECK a b"] { XCTAssertNil(Wire.checkNonce(bad), bad) }
    }

    /// The same values are checked in the phone app's LinkCodeTest, so both sides must agree.
    func testSignatureMatchesThePhone() {
        let code = "ABCDEFGHJKLMNPQR"
        XCTAssertEqual(LinkCode.sign(nonce: "nonce-1", locked: true, code: code), "d69c0b98143bdcecb66de7c37524b958997e57870fcfc3398d6c883b55141848")
        XCTAssertEqual(Wire.reply(nonce: "nonce-1", locked: false, code: code), "REPLY nonce-1 UNLOCKED 67ccf96f7ee501a0c97df837349b8cabaffb53857db134f7b6afde1f79e83c57")
    }

    /// The same text is read in the phone app's LinkCodeTest.
    func testQrText() { XCTAssertEqual(LinkCode.qrText("ABCDEFGHJKLMNPQR"), "unlatch:ABCDEFGHJKLMNPQR") }

    func testVersions() {
        XCTAssertTrue(Version("1.9.0")! < Version("1.10.0")!)
        XCTAssertTrue(Version("1.0.9")! < Version("1.1.0\n")!)
        XCTAssertEqual(Version("1.2.3-test"), Version("1.2.3"))
        XCTAssertTrue(Version("0.0.0")!.isDevelopment)
        for bad in ["", "1.2", "1.2.3.4", "v1.2.3", "1.x.3", "<html>"] { XCTAssertNil(Version(bad), bad) }
    }

    func testGeneratedCodes() {
        let a = LinkCode.generate()!
        XCTAssertEqual(a.count, 16)
        XCTAssertNotEqual(a, LinkCode.generate()!)
        XCTAssertEqual(LinkCode.grouped("ABCDEFGHJKLMNPQR"), "ABCD-EFGH-JKLM-NPQR")
    }
}
