import XCTest
@testable import UnlatchCore

final class StuckLinkTests: XCTestCase {
    private var stuck = StuckLink()
    private var restarts = StuckLink.Restarts()
    private let quiet = StuckLink.quietSeconds

    private func check(_ now: TimeInterval, phone: Bool = true, open: Bool = false) -> Bool {
        stuck.shouldRestart(phoneConnected: phone, linkOpen: open, now: now, restarts: &restarts)
    }

    func testRestartsOnlyAfterTheQuietTime() {
        XCTAssertFalse(check(10))
        XCTAssertFalse(check(10 + quiet - 1))
        XCTAssertTrue(check(10 + quiet))
    }

    func testAnOpenLinkOrNoPhoneStartsTheQuietTimeAgain() {
        XCTAssertFalse(check(0))
        XCTAssertFalse(check(quiet, open: true))
        XCTAssertFalse(check(quiet + 1))
        XCTAssertFalse(check(2 * quiet, phone: false))
        XCTAssertFalse(check(3 * quiet))
    }

    func testStopsAfterRestartsThatBroughtNoCall() {
        var made = 0
        for step in 0...10 where check(Double(step) * quiet) { made += 1 }
        XCTAssertEqual(made, StuckLink.limitWithoutCall)
    }

    func testACallAllowsMoreUpToTheLimitForOneBoot() {
        var made = 0
        for step in 0...20 {
            if check(Double(step) * quiet) { made += 1 }
            restarts.phoneCalled()
        }
        XCTAssertEqual(made, StuckLink.limitPerBoot)
    }

    func testANewBootStartsCountingAgain() {
        for step in 0...20 {
            _ = check(1000 + Double(step) * quiet)
            restarts.phoneCalled()
        }
        stuck = StuckLink()
        XCTAssertFalse(check(5))
        XCTAssertTrue(check(5 + quiet))
        XCTAssertEqual(restarts.sinceBoot, 1)
    }
}
