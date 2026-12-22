import XCTest
@testable import UnlatchCore

final class WireTests: XCTestCase {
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

    /// The same line is written in the phone app's MacMessageTest.
    func testPhoneVersion() {
        XCTAssertEqual(Wire.phoneVersion("VERSION 1.2.3"), Version("1.2.3"))
        XCTAssertNil(Wire.checkNonce("VERSION 1.2.3"))
        for bad in ["", "VERSION", "VERSION 1.2", "VERSION 1.2.3 extra", "CHECK abc"] { XCTAssertNil(Wire.phoneVersion(bad), bad) }
    }

    /// The same lines are read in the phone app's MacMessageTest.
    func testLinesForThePhone() {
        XCTAssertEqual(Wire.state(locked: true), "STATE LOCKED")
        XCTAssertEqual(Wire.version(Version("1.2.3")!), "VERSION 1.2.3")
    }

    /// macOS refuses to send a line longer than one Bluetooth packet, 127 bytes by default.
    func testLongestLineFitsInOnePacket() {
        let nonce = UUID().uuidString // The same length as the phone's.
        XCTAssertLessThan(Wire.reply(nonce: nonce, locked: false, code: "ABCDEFGHJKLMNPQR").utf8.count + 1, 127)
    }
}
