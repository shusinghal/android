import XCTest
@testable import FootageCore

final class ReviewStateTests: XCTestCase {
    func testRejectAndRestore() {
        var state = ReviewState()
        state.set(.reject, for: "photo-1")
        XCTAssertEqual(state.decision(for: "photo-1"), .reject)
        XCTAssertEqual(state.rejectedIDs, ["photo-1"])
        state.restore("photo-1")
        XCTAssertNil(state.decision(for: "photo-1"))
        XCTAssertTrue(state.rejectedIDs.isEmpty)
    }

    func testKeepDecisionCanReplaceReject() {
        var state = ReviewState()
        state.set(.reject, for: "p")
        state.set(.keep, for: "p")
        XCTAssertEqual(state.decision(for: "p"), .keep)
        XCTAssertTrue(state.rejectedIDs.isEmpty)
    }

    func testUnknownRestoreIsNoOp() {
        var state = ReviewState()
        state.restore("missing")
        XCTAssertTrue(state.decisions.isEmpty)
    }

    func testStateRoundTripsThroughCodable() throws {
        var state = ReviewState()
        state.set(.reject, for: "a")
        state.set(.keep, for: "b")
        let data = try JSONEncoder().encode(state)
        let decoded = try JSONDecoder().decode(ReviewState.self, from: data)
        XCTAssertEqual(decoded.decision(for: "a"), .reject)
        XCTAssertEqual(decoded.decision(for: "b"), .keep)
    }
}
