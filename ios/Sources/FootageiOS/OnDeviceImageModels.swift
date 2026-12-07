import Foundation
import CoreGraphics
import TensorFlowLite

public enum OnDeviceModelError: Error {
    case modelFileMissing(String)
    case unexpectedTensorShape(String)
    case invalidModelOutput(String)
    case imagePreprocessingFailed
}

/// Runs the same bundled NIMA and MobileNetV3 TFLite assets used by Android.
/// The NIMA result is only the neural aesthetic component, not the final
/// Footage quality score (which also includes technical and subject checks).
public final class OnDeviceImageModels: @unchecked Sendable {
    private let lock = NSLock()
    private var nimaInterpreter: Interpreter
    private var embeddingInterpreter: Interpreter
    private var faceInterpreter: Interpreter
    private let inputSize = 224

    public init(bundle: Bundle = .main, threadCount: Int = 2) throws {
        guard let nimaPath = bundle.path(forResource: "nima_aesthetic", ofType: "tflite") else {
            throw OnDeviceModelError.modelFileMissing("nima_aesthetic.tflite")
        }
        guard let embeddingPath = bundle.path(forResource: "mobilenet_v3_feature_vector", ofType: "tflite") else {
            throw OnDeviceModelError.modelFileMissing("mobilenet_v3_feature_vector.tflite")
        }

        var options = Interpreter.Options()
        options.threadCount = max(1, threadCount)
        let nima = try Interpreter(modelPath: nimaPath, options: options)
        guard let facePath = bundle.path(forResource: "facenet_mobile", ofType: "tflite") else {
            throw OnDeviceModelError.modelFileMissing("facenet_mobile.tflite")
        }
        let embedding = try Interpreter(modelPath: embeddingPath, options: options)
        let face = try Interpreter(modelPath: facePath, options: options)
        try nima.allocateTensors()
        try embedding.allocateTensors()
        try face.allocateTensors()

        let nimaInput = try nima.input(at: 0).shape.dimensions
        let nimaOutput = try nima.output(at: 0).shape.dimensions
        let embeddingInput = try embedding.input(at: 0).shape.dimensions
        let embeddingOutput = try embedding.output(at: 0).shape.dimensions
        let faceInput = try face.input(at: 0).shape.dimensions
        let faceOutput = try face.output(at: 0).shape.dimensions

        guard nimaInput == [1, 224, 224, 3], nimaOutput.reduce(1, *) == 10 else {
            throw OnDeviceModelError.unexpectedTensorShape("NIMA input/output: \(nimaInput) / \(nimaOutput)")
        }
        guard embeddingInput == [1, 224, 224, 3], embeddingOutput.reduce(1, *) == 1280 else {
            throw OnDeviceModelError.unexpectedTensorShape("MobileNet input/output: \(embeddingInput) / \(embeddingOutput)")
        }
        guard faceInput == [1, 112, 112, 3], faceOutput.reduce(1, *) == 192 else {
            throw OnDeviceModelError.unexpectedTensorShape("FaceNet input/output: \(faceInput) / \(faceOutput)")
        }

        self.nimaInterpreter = nima
        self.embeddingInterpreter = embedding
        self.faceInterpreter = face
    }

    /// Returns NIMA's expected rating normalized to 0...1, matching Android.
    public func nimaAestheticScore(for image: CGImage) throws -> Double {
        let input = try Self.rgbTensor(from: image, normalization: .unit)
        let inputData = Self.data(from: input)

        lock.lock()
        defer { lock.unlock() }
        try nimaInterpreter.copy(inputData, toInputAt: 0)
        try nimaInterpreter.invoke()
        let output = try nimaInterpreter.output(at: 0).data
        let distribution = Self.floatArray(from: output)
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

    /// Returns the MobileNetV3 1,280-dimensional feature vector used for
    /// cosine similarity in Android's deep-analysis path.
    public func visualEmbedding(for image: CGImage) throws -> [Float] {
        let input = try Self.rgbTensor(from: image, normalization: .minusOneToOne)
        let inputData = Self.data(from: input)

        lock.lock()
        defer { lock.unlock() }
        try embeddingInterpreter.copy(inputData, toInputAt: 0)
        try embeddingInterpreter.invoke()
        let output = try embeddingInterpreter.output(at: 0).data
        let vector = Self.floatArray(from: output)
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
        try faceInterpreter.copy(inputData, toInputAt: 0)
        try faceInterpreter.invoke()
        let output = try faceInterpreter.output(at: 0).data
        let vector = Self.floatArray(from: output)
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

    private enum Normalization {
        case unit
        case minusOneToOne
        case faceNet
    }

    private static func rgbTensor(from image: CGImage, size: Int = 224, normalization: Normalization) throws -> [Float] {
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
