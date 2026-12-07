import Foundation

public enum ReviewDecision: String, Codable, Sendable {
    case keep
    case reject
}

public struct ReviewState: Codable, Sendable {
    private(set) public var decisions: [String: ReviewDecision] = [:]

    public init(decisions: [String: ReviewDecision] = [:]) {
        self.decisions = decisions
    }

    public mutating func set(_ decision: ReviewDecision, for photoID: String) {
        decisions[photoID] = decision
    }

    public mutating func restore(_ photoID: String) {
        decisions.removeValue(forKey: photoID)
    }

    public func decision(for photoID: String) -> ReviewDecision? {
        decisions[photoID]
    }

    public var rejectedIDs: Set<String> {
        Set(decisions.compactMap { $0.value == .reject ? $0.key : nil })
    }
}
