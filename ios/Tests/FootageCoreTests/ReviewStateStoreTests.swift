import XCTest
@testable import FootageCore

final class ReviewStateStoreTests: XCTestCase {
    func testMissingFileLoadsEmptyState() async throws {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString).appendingPathComponent("state.json")
        let store = ReviewStateStore(fileURL: url)
        let state = try await store.load()
        XCTAssertTrue(state.decisions.isEmpty)
    }

    func testSaveAndLoadRoundTrip() async throws {
        let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let store = ReviewStateStore(fileURL: directory.appendingPathComponent("state.json"))
        var state = ReviewState()
        state.set(.reject, for: "photo-a")
        state.set(.keep, for: "photo-b")
        try await store.save(state)
        let loaded = try await store.load()
        XCTAssertEqual(loaded.decision(for: "photo-a"), .reject)
        XCTAssertEqual(loaded.decision(for: "photo-b"), .keep)
        try? FileManager.default.removeItem(at: directory)
    }

    func testCorruptFileFailsExplicitly() async throws {
        let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        let url = directory.appendingPathComponent("state.json")
        try Data("not-json".utf8).write(to: url)
        let store = ReviewStateStore(fileURL: url)
        do {
            _ = try await store.load()
            XCTFail("Expected corrupt state error")
        } catch {
            XCTAssertTrue(error is ReviewStateStore.PersistenceError)
        }
        try? FileManager.default.removeItem(at: directory)
    }
}
