import XCTest
@testable import UnlatchCore

final class VersionTests: XCTestCase {
    /// The same pairs are checked in the phone app's VersionTest.
    func testOnlyANewFirstNumberBreaksTheTwoApps() {
        XCTAssertTrue(Version("1.0.0")!.worksWith(Version("1.99.99")!))
        XCTAssertFalse(Version("1.9.0")!.worksWith(Version("2.0.0")!))
        XCTAssertFalse(Version("2.0.0")!.worksWith(Version("1.9.0")!))
        XCTAssertTrue(Version("0.0.0")!.worksWith(Version("2.0.0")!))
        XCTAssertTrue(Version("2.0.0")!.worksWith(Version("0.0.0")!))
    }

    func testVersions() {
        XCTAssertTrue(Version("1.9.0")! < Version("1.10.0")!)
        XCTAssertTrue(Version("1.0.9")! < Version("1.1.0\n")!)
        XCTAssertEqual(Version("1.2.3-test"), Version("1.2.3"))
        XCTAssertTrue(Version("0.0.0")!.isDevelopment)
        for bad in ["", "1.2", "1.2.3.4", "v1.2.3", "1.x.3", "<html>"] { XCTAssertNil(Version(bad), bad) }
    }
}
