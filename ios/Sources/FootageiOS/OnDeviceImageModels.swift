import Foundation
import CoreGraphics
import TensorFlowLite

public enum OnDeviceModelError: Error {
    case modelFileMissing(String)
    case unexpectedTensorShape(String)
    case invalidModelOutput(String)
    case imagePreprocessingFailed
}

/// Uses the same NIMA, MobileNetV3, and MobileFaceNet TFLite assets as Android.
/// Interpreters are loaded lazily so standard analysis does not pay the memory
/// cost of deep models.
public final class OnDeviceImageModels: @unchecked Sendable {
    private let lock = NSLock()
    private let nimaPath: String
    private let embeddingPath: String
    private let facePath: String
    private let threadCount: Int
    private var nimaInterpreter: Interpreter?
    private var embeddingInterpreter: Interpreter?
    private var faceInterpreter: Interpreter?

    public init(bundle: Bundle = .main, threadCount: Int = 2) throws {
        guard let nimaPath = bundle.path(forResource: "nima_aesthetic", ofType: "tflite") else {
            throw OnDeviceModelError.modelFileMissing("nima_aesthetic.tflite")
        }
        guard let embeddingPath = bundle.path(forResource: "mobilenet_v3_feature_vector", ofType: "tflite") else {
            throw OnDeviceModelError.modelFileMissing("mobilenet_v3_feature_vector.tflite")
        }
        guard let facePath = bundle.path(forResource: "facenet_mobile", ofType: "tflite") else {
            throw OnDeviceModelError.modelFileMissing("facenet_mobile.tflite")
        }
        self.nimaPath = nimaPath
        self.embeddingPath = embeddingPath
        self.facePath = facePath
        self.threadCount = max(1, threadCount)
    }

    /// Returns NIMA's expected rating normalized to 0...1, matching Android.
    public func nimaAestheticScore(for image: CGImage) throws -> Double {
        let input = try Self.rgbTensor(from: image, size: 224, normalization: .unit)
        let inputData = Self.data(from: input)
        lock.lock()
        defer { lock.unlock() }
        let interpreter = try loadNIMA()
        try interpreter.copy(inputData, toInputAt: 0)
        try interpreter.invoke()
        let distribution = Self.floatArray(from: try interpreter.output(at: 0).data)
        guard distribution.count == 10, distribution.allSatisfy({ $0.isFinite && $0 >= 0 }) else {
            throw OnDeviceModelError.invalidModelOutput("NIMA must return 10 finite non-negative values")
        }
        let total = distribution.reduce(0, +)
        guard total > 0 else { throw OnDeviceModelError.invalidModelOutput("NIMA returned an empty distribution") }
        let expected = distribution.enumerated().reduce(0.0) { partial, pair in
            partial + Double(pair.element) * Double(pair.offset + 1)
        }
        return min(1, max(0, expected / total / 10))
    }

    /// Returns the MobileNetV3 1,280-dimensional feature vector used for cosine similarity.
    public func visualEmbedding(for image: CGImage) throws -> [Float] {
        let input = try Self.rgbTensor(from: image, size: 224, normalization: .minusOneToOne)
        let inputData = Self.data(from: input)
        lock.lock()
        defer { lock.unlock() }
        let interpreter = try loadEmbedding()
        try interpreter.copy(inputData, toInputAt: 0)
        try interpreter.invoke()
        let vector = Self.floatArray(from: try interpreter.output(at: 0).data)
        guard vector.count == 1280, vector.allSatisfy(\.isFinite) else {
            throw OnDeviceModelError.invalidModelOutput("MobileNet must return 1,280 finite floats")
        }
        return vector
    }

    /// Returns the 192-dimensional MobileFaceNet identity vector for a face crop.
    public func faceEmbedding(for faceCrop: CGImage) throws -> [Float] {
        let input = try Self.rgbTensor(from: faceCrop, size: 112, normalization: .faceNet)
        let inputData = Self.data(from: input)
        lock.lock()
        defer { lock.unlock() }
        let interpreter = try loadFaceNet()
        try interpreter.copy(inputData, toInputAt: 0)
        try interpreter.invoke()
        let vector = Self.floatArray(from: try interpreter.output(at: 0).data)
        guard vector.count == 192, vector.allSatisfy(\.isFinite) else {
            throw OnDeviceModelError.invalidModelOutput("FaceNet must return 192 finite floats")
        }
        return vector
    }

    public static func cosineSimilarity(_ first: [Float], _ second: [Float]) -> Double {
        guard !first.isEmpty, first.count == second.count else { return 0 }
        var dot = 0.0
        var firstNorm = 0.0
        var secondNorm = 0.0
        for index in first.indices {
            let a = Double(first[index])
            let b = Double(second[index])
            dot += a * b
            firstNorm += a * a
            secondNorm += b * b
        }
        let denominator = sqrt(firstNorm) * sqrt(secondNorm)
        guard denominator > 0 else { return 0 }
        return min(1, max(-1, dot / denominator))
    }

    // These helpers are called only while lock is held.
    private func loadNIMA() throws -> Interpreter {
        if let nimaInterpreter { return nimaInterpreter }
        let interpreter = try makeInterpreter(path: nimaPath)
        let input = try interpreter.input(at: 0).shape.dimensions
        let output = try interpreter.output(at: 0).shape.dimensions
        guard input == [1, 224, 224, 3], output.reduce(1, *) == 10 else {
            throw OnDeviceModelError.unexpectedTensorShape("NIMA input/output: \(input) / \(output)")
        }
        nimaInterpreter = interpreter
        return interpreter
    }

    private func loadEmbedding() throws -> Interpreter {
        if let embeddingInterpreter { return embeddingInterpreter }
        let interpreter = try makeInterpreter(path: embeddingPath)
        let input = try interpreter.input(at: 0).shape.dimensions
        let output = try interpreter.output(at: 0).shape.dimensions
        guard input == [1, 224, 224, 3], output.reduce(1, *) == 1280 else {
            throw OnDeviceModelError.unexpectedTensorShape("MobileNet input/output: \(input) / \(output)")
        }
        embeddingInterpreter = interpreter
        return interpreter
    }

    private func loadFaceNet() throws -> Interpreter {
        if let faceInterpreter { return faceInterpreter }
        let interpreter = try makeInterpreter(path: facePath)
        let input = try interpreter.input(at: 0).shape.dimensions
        let output = try interpreter.output(at: 0).shape.dimensions
        guard input == [1, 112, 112, 3], output.reduce(1, *) == 192 else {
            throw OnDeviceModelError.unexpectedTensorShape("FaceNet input/output: \(input) / \(output)")
        }
        faceInterpreter = interpreter
        return interpreter
    }

    private func makeInterpreter(path: String) throws -> Interpreter {
        var options = Interpreter.Options()
        options.threadCount = threadCount
        let interpreter = try Interpreter(modelPath: path, options: options)
        try interpreter.allocateTensors()
        return interpreter
    }

    private enum Normalization {
        case unit
        case minusOneToOne
        case faceNet
    }

    private static func rgbTensor(from image: CGImage, size: Int, normalization: Normalization) throws -> [Float] {
        let width = size
        let height = size
        var pixels = [UInt8](repeating: 0, count: width * height * 4)
        let rendered = pixels.withUnsafeMutableBytes { buffer -> Bool in
            guard let context = CGContext(
                data: buffer.baseAddress,
                width: width,
                height: height,
                bitsPerComponent: 8,
                bytesPerRow: width * 4,
                space: CGColorSpaceCreateDeviceRGB(),
                bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue | CGBitmapInfo.byteOrder32Big.rawValue
            ) else { return false }
            context.interpolationQuality = .high
            context.translateBy(x: 0, y: CGFloat(height))
            context.scaleBy(x: 1, y: -1)
            context.draw(image, in: CGRect(x: 0, y: 0, width: CGFloat(width), height: CGFloat(height)))
            return true
        }
        guard rendered else { throw OnDeviceModelError.imagePreprocessingFailed }

        var values = [Float]()
        values.reserveCapacity(width * height * 3)
        for index in stride(from: 0, to: pixels.count, by: 4) {
            for channel in 0..<3 {
                let value = Float(pixels[index + channel])
                switch normalization {
                case .unit: values.append(value / 255)
                case .minusOneToOne: values.append((value - 127.5) / 127.5)
                case .faceNet: values.append((value - 127.5) / 128)
                }
            }
        }
        return values
    }

    private static func data(from values: [Float]) -> Data {
        values.withUnsafeBufferPointer { Data(buffer: $0) }
    }

    private static func floatArray(from data: Data) -> [Float] {
        data.withUnsafeBytes { rawBuffer in
            Array(rawBuffer.bindMemory(to: Float.self))
        }
    }
}
