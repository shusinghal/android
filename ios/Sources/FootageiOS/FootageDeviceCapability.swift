import Foundation
import os

/// Runtime support policy for memory-intensive on-device curation.
/// Browsing remains available on older devices; analysis is gated conservatively.
public enum FootageDeviceCapability {
    public static let minimumPhysicalMemoryBytes: UInt64 = 8 * 1024 * 1024 * 1024
    public static let minimumAvailableMemoryBytes: UInt64 = 1536 * 1024 * 1024

    public static var analysisBlockReason: String? {
        let process = ProcessInfo.processInfo
        guard process.physicalMemory >= minimumPhysicalMemoryBytes else {
            return "This iPhone does not meet Footage's 8 GB RAM requirement for on-device analysis. Photo browsing remains available."
        }
        guard UInt64(os_proc_available_memory()) >= minimumAvailableMemoryBytes else {
            return "There is not enough memory available to analyze this library right now. Close other apps and try again."
        }
        guard process.thermalState != .serious && process.thermalState != .critical else {
            return "The iPhone is too warm for sustained photo analysis. Let it cool down and try again."
        }
        return nil
    }
}
