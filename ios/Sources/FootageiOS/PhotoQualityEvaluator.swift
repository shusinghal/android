import Foundation
import CoreGraphics
import Vision

public struct PhotoQualityBreakdown: Sendable {
    public let technical: Double
    public let expression: Double
    public let aesthetic: Double
}

public struct PhotoQualityAssessment: Sendable {
    public let score: Double
    public let rejectionReason: PhotoRejectionReason
    public let breakdown: PhotoQualityBreakdown
}

/// Ports the Android heuristic + NIMA + subject-aware scoring flow.
/// Vision does not expose ML Kit's eye-open/smile probabilities; when those
/// signals are unavailable, the Android policy's missing-probability fallback
/// (0.7 for detected faces) is used rather than inventing expression data.
public final class PhotoQualityEvaluator: @unchecked Sendable {
    private let models: OnDeviceImageModels

    public init(models: OnDeviceImageModels) {
        self.models = models
    }

    public func evaluate(_ image: CGImage, deepAnalysis: Bool) throws -> PhotoQualityAssessment {
        let image = try resized(image, maxWidth: 1920, maxHeight: 1080)
        let facesRequest = VNDetectFaceRectanglesRequest()
        let saliencyRequest = VNGenerateObjectnessBasedSaliencyImageRequest()
        try VNImageRequestHandler(cgImage: image).perform([facesRequest, saliencyRequest])
        let faces = (facesRequest.results ?? [])
            .filter { $0.boundingBox.width * $0.boundingBox.height > 0.015 }
            .sorted { $0.boundingBox.width > $1.boundingBox.width }
            .prefix(4)
        let salientBoxes = (saliencyRequest.results?.first?.salientObjects ?? [])
            .sorted { $0.boundingBox.width > $1.boundingBox.width }
            .prefix(3)
            .map(\.boundingBox)
        let subjectBoxes = faces.isEmpty ? Array(salientBoxes) : faces.map(\.boundingBox)
        let subjectBounds = unionBounds(subjectBoxes, width: image.width, height: image.height)
        let pixels = try raster(image)

        let technical = technicalMetrics(pixels, width: image.width, height: image.height, subjectBounds: subjectBounds)
        let heuristic = aestheticHeuristic(
            pixels, width: image.width, height: image.height,
            faces: faces.map(\.boundingBox), subjectBounds: subjectBounds
        )
        let aesthetic: Double
        if deepAnalysis {
            let nima = try models.nimaAestheticScore(for: image)
            aesthetic = nima * 0.7 + heuristic * 0.3
        } else {
            aesthetic = heuristic
        }

        let expression = faces.isEmpty ? 0.8 : 0.7
        if technical.sharpness < 0.12 {
            return PhotoQualityAssessment(
                score: 10,
                rejectionReason: .blurry,
                breakdown: PhotoQualityBreakdown(technical: technical.score, expression: 0, aesthetic: 0)
            )
        }
        let nightBoost = technical.isNight && technical.subjectLuminance >= 0.12 && technical.sharpness >= 0.35 ? 0.18 : 0
        let final = min(1, max(0, expression * 0.4 + technical.score * 0.2 + aesthetic * 0.4 + nightBoost))

        let reason: PhotoRejectionReason
        if technical.sharpness < 0.12 {
            reason = .blurry
        } else if technical.exposureHealth < 0.3 && !(technical.isNight && technical.subjectLuminance >= 0.12) {
            reason = .poorLighting
        } else if final < 0.70 {
            reason = .lowQuality
        } else {
            reason = .none
        }
        return PhotoQualityAssessment(
            score: final * 100,
            rejectionReason: reason,
            breakdown: PhotoQualityBreakdown(
                technical: technical.score,
                expression: expression,
                aesthetic: aesthetic
            )
        )
    }

    private struct Technical {
        let score: Double
        let sharpness: Double
        let exposureHealth: Double
        let isNight: Bool
        let subjectLuminance: Double
    }

    private func technicalMetrics(_ p: [UInt8], width w: Int, height h: Int, subjectBounds: CGRect?) -> Technical {
        let bounds = subjectBounds ?? CGRect(x: CGFloat(w) * 0.25, y: CGFloat(h) * 0.25, width: CGFloat(w) * 0.5, height: CGFloat(h) * 0.5)
        let step = max(1, Int(sqrt(Double(w * h) / 1000)))
        var subjectCount = 0, backgroundCount = 0
        var subjectLum = 0.0
        var subjectCrushed = 0, subjectClipped = 0, backgroundCrushed = 0
        var totalCrushed = 0, totalClipped = 0, totalCount = 0

        for y in stride(from: 0, to: h, by: step) {
            for x in stride(from: 0, to: w, by: step) {
                let lum = luminance(p, width: w, x: x, y: y)
                if bounds.contains(CGPoint(x: CGFloat(x), y: CGFloat(y))) {
                    subjectCount += 1
                    subjectLum += lum
                    if lum < 0.025 { subjectCrushed += 1 }
                    if lum > 0.980 { subjectClipped += 1 }
                } else {
                    backgroundCount += 1
                    if lum < 0.025 { backgroundCrushed += 1 }
                }
                if lum < 0.025 { totalCrushed += 1 }
                if lum > 0.980 { totalClipped += 1 }
                totalCount += 1
            }
        }

        let avgSubject = subjectCount > 0 ? subjectLum / Double(subjectCount) : 0.5
        let backgroundCrushedRatio = backgroundCount > 0 ? Double(backgroundCrushed) / Double(backgroundCount) : 0
        let subjectCrushedRatio = subjectCount > 0 ? Double(subjectCrushed) / Double(subjectCount) : 0
        let subjectClippedRatio = subjectCount > 0 ? Double(subjectClipped) / Double(subjectCount) : 0
        let isNight = backgroundCrushedRatio > 0.45 && (avgSubject >= 0.15 || subjectClippedRatio < 0.15)

        let exposure: Double
        if isNight {
            exposure = min(1, max(0.35, 1 - (subjectCrushedRatio * 1.2 + subjectClippedRatio * 1.5)))
        } else {
            let crushed = totalCount > 0 ? Double(totalCrushed) / Double(totalCount) : 0
            let clipped = totalCount > 0 ? Double(totalClipped) / Double(totalCount) : 0
            exposure = min(1, max(0, 1 - (crushed * 1.2 + clipped * 2.0)))
        }

        let left = max(1, Int(bounds.minX))
        let top = max(1, Int(bounds.minY))
        let right = min(w - 1, Int(bounds.maxX))
        let bottom = min(h - 1, Int(bounds.maxY))
        let sharpStep = max(4, Int(sqrt(Double(w * h) / 30000)))
        var laplacianVariance = 0.0
        var lapSamples = 0
        if right > left && bottom > top {
            for y in stride(from: top, to: bottom, by: sharpStep) {
                for x in stride(from: left, to: right, by: sharpStep) {
                    let center = luminance(p, width: w, x: x, y: y)
                    let lap = luminance(p, width: w, x: x - 1, y: y)
                        + luminance(p, width: w, x: x + 1, y: y)
                        + luminance(p, width: w, x: x, y: y - 1)
                        + luminance(p, width: w, x: x, y: y + 1)
                        - 4 * center
                    laplacianVariance += lap * lap
                    lapSamples += 1
                }
            }
        }
        let sharpness = lapSamples > 0 ? min(1, max(0, (laplacianVariance / Double(lapSamples)) * 1000)) : 0.5
        return Technical(
            score: sharpness * 0.7 + exposure * 0.3,
            sharpness: sharpness,
            exposureHealth: exposure,
            isNight: isNight,
            subjectLuminance: avgSubject
        )
    }

    private func aestheticHeuristic(
        _ pixels: [UInt8], width w: Int, height h: Int,
        faces: [CGRect], subjectBounds: CGRect?
    ) -> Double {
        let composition: Double
        if !faces.isEmpty {
            let ideals = [(1.0 / 3, 1.0 / 3), (2.0 / 3, 1.0 / 3), (1.0 / 3, 2.0 / 3), (2.0 / 3, 2.0 / 3)]
            var best = 0.0
            for face in faces {
                let centerX = Double(face.midX) * Double(w)
                let centerY = (1 - Double(face.midY)) * Double(h)
                for (ix, iy) in ideals {
                    let dx = abs(centerX - ix * Double(w)) / (Double(w) / 2)
                    let dy = abs(centerY - iy * Double(h)) / (Double(h) / 2)
                    best = max(best, min(1, max(0, 1 - sqrt(dx * dx + dy * dy) / 1.2)))
                }
            }
            composition = best
        } else if let subjectBounds, !subjectBounds.isEmpty {
            let ideals = [(1.0 / 3, 1.0 / 3), (2.0 / 3, 1.0 / 3), (1.0 / 3, 2.0 / 3), (2.0 / 3, 2.0 / 3)]
            composition = ideals.map { ix, iy in
                let dx = abs(Double(subjectBounds.midX) - ix * Double(w)) / (Double(w) / 2)
                let dy = abs(Double(subjectBounds.midY) - iy * Double(h)) / (Double(h) / 2)
                return min(1, max(0, 1 - sqrt(dx * dx + dy * dy) / 1.2))
            }.max() ?? 0
        } else {
            composition = nonFacialComposition(pixels, width: w, height: h)
        }

        let samples500 = sampledPixels(pixels, width: w, height: h, maxSamples: 500)
        var saturations: [Double] = []
        var luminances: [Double] = []
        for pixel in samples500 {
            let hsvValue = hsv(pixel, pixels)
            saturations.append(hsvValue.s)
            luminances.append(luminance(pixel, pixels))
        }
        let averageSaturation = saturations.isEmpty ? 0.5 : saturations.reduce(0, +) / Double(saturations.count)
        let saturationSpread = (saturations.max() ?? 0) - (saturations.min() ?? 0)
        let saturationScore: Double
        if (0.15...0.75).contains(averageSaturation) { saturationScore = 1 }
        else if averageSaturation < 0.15 { saturationScore = min(1, max(0.3, averageSaturation / 0.15)) }
        else { saturationScore = min(1, max(0.4, 1 - (averageSaturation - 0.75) * 2)) }
        let color = saturationScore * 0.7 + min(1, max(0, saturationSpread)) * 0.3

        let minLum = luminances.min() ?? 0
        let maxLum = luminances.max() ?? 0
        let mean = luminances.isEmpty ? 0.5 : luminances.reduce(0, +) / Double(luminances.count)
        let variance = luminances.isEmpty ? 0 : luminances.reduce(0) { $0 + ($1 - mean) * ($1 - mean) } / Double(luminances.count)
        let stdDev = sqrt(max(0, variance))
        let contrast = min(1, max(0, (maxLum - minLum))) * 0.5 + min(1, max(0.3, stdDev / 0.25)) * 0.5

        let samples1000 = sampledPixels(pixels, width: w, height: h, maxSamples: 1000).map { luminance($0, pixels) }
        let avgBrightness = samples1000.isEmpty ? 0.5 : samples1000.reduce(0, +) / Double(samples1000.count)
        let highlightRatio = Double(samples1000.filter { $0 > 0.98 }.count) / Double(max(1, samples1000.count))
        let shadowRatio = Double(samples1000.filter { $0 < 0.02 }.count) / Double(max(1, samples1000.count))
        let brightness = (1 - abs(avgBrightness - 0.5)) * 0.4
            + min(1, max(0, 1 - (highlightRatio * 2 + shadowRatio * 1.5))) * 0.6

        return min(1, max(0, composition * 0.35 + color * 0.25 + contrast * 0.20 + brightness * 0.20))
    }

    private func nonFacialComposition(_ pixels: [UInt8], width w: Int, height h: Int) -> Double {
        let scale = min(1, 256 / Double(max(w, h)))
        let sw = max(3, Int(Double(w) * scale))
        let sh = max(3, Int(Double(h) * scale))
        var grid = [Double](repeating: 0, count: 9)
        var counts = [Int](repeating: 0, count: 9)
        for cy in 0..<3 {
            for cx in 0..<3 {
                let cell = cy * 3 + cx
                let startX = cx * (sw / 3)
                let startY = cy * (sh / 3)
                let endX = cx == 2 ? sw - 1 : startX + sw / 3 - 1
                let endY = cy == 2 ? sh - 1 : startY + sh / 3 - 1
                for y in stride(from: startY, to: max(startY, endY), by: 2) {
                    for x in stride(from: startX, to: max(startX, endX), by: 2) {
                        let lum = luminance(pixels, width: w, x: min(w - 1, x * w / sw), y: min(h - 1, y * h / sh))
                        let right = luminance(pixels, width: w, x: min(w - 1, (x + 1) * w / sw), y: min(h - 1, y * h / sh))
                        let down = luminance(pixels, width: w, x: min(w - 1, x * w / sw), y: min(h - 1, (y + 1) * h / sh))
                        grid[cell] += sqrt(pow(right - lum, 2) + pow(down - lum, 2))
                        counts[cell] += 1
                    }
                }
                if counts[cell] > 0 { grid[cell] /= Double(counts[cell]) }
            }
        }
        let total = grid.reduce(0, +)
        if total <= 0.0001 { return 0.5 }
        let power = grid[1] + grid[3] + grid[5] + grid[7]
        let balance = 1 - abs(grid[3] + grid[0] + grid[6] - (grid[5] + grid[2] + grid[8])) / total
        return min(0.95, max(0.35, ((power + grid[4] * 0.8) / total) * 0.6 + balance * 0.4))
    }

    private func sampledPixels(_ pixels: [UInt8], width w: Int, height h: Int, maxSamples: Int) -> [Int] {
        let step = max(1, Int(sqrt(Double(w * h) / Double(maxSamples))))
        var result: [Int] = []
        result.reserveCapacity(maxSamples)
        outer: for y in stride(from: 0, to: h, by: step) {
            for x in stride(from: 0, to: w, by: step) {
                result.append((y * w + x) * 4)
                if result.count == maxSamples { break outer }
            }
        }
        return result
    }

    private func luminance(_ pixels: [UInt8], width: Int, x: Int, y: Int) -> Double {
        let i = (y * width + x) * 4
        return (0.299 * Double(pixels[i]) + 0.587 * Double(pixels[i + 1]) + 0.114 * Double(pixels[i + 2])) / 255
    }

    private func hsv(_ rgb: (Double, Double, Double)) -> (h: Double, s: Double, v: Double) {
        let (r, g, b) = rgb
        let maximum = max(r, max(g, b))
        let minimum = min(r, min(g, b))
        let delta = maximum - minimum
        var hue = 0.0
        if delta > 0 {
            if maximum == r { hue = 60 * ( (g - b) / delta).truncatingRemainder(dividingBy: 6) }
            else if maximum == g { hue = 60 * ((b - r) / delta + 2) }
            else { hue = 60 * ((r - g) / delta + 4) }
        }
        if hue < 0 { hue += 360 }
        return (hue, maximum == 0 ? 0 : delta / maximum, maximum)
    }

    private func hsv(_ offset: Int, _ pixels: [UInt8]) -> (h: Double, s: Double, v: Double) {
        let r = Double(pixels[offset]) / 255
        let g = Double(pixels[offset + 1]) / 255
        let b = Double(pixels[offset + 2]) / 255
        return hsv((r, g, b))
    }

    private func luminance(_ offset: Int, _ pixels: [UInt8]) -> Double {
        (0.299 * Double(pixels[offset]) + 0.587 * Double(pixels[offset + 1]) + 0.114 * Double(pixels[offset + 2])) / 255
    }

    private func resized(_ image: CGImage, maxWidth: Int, maxHeight: Int) throws -> CGImage {
        let scale = min(1, min(Double(maxWidth) / Double(image.width), Double(maxHeight) / Double(image.height)))
        let width = max(1, Int((Double(image.width) * scale).rounded()))
        let height = max(1, Int((Double(image.height) * scale).rounded()))
        guard let context = CGContext(
            data: nil, width: width, height: height, bitsPerComponent: 8,
            bytesPerRow: 0, space: CGColorSpaceCreateDeviceRGB(),
            bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue | CGBitmapInfo.byteOrder32Big.rawValue
        ), let output = {
            context.interpolationQuality = .high
            context.translateBy(x: 0, y: CGFloat(height))
            context.scaleBy(x: 1, y: -1)
            context.draw(image, in: CGRect(x: 0, y: 0, width: CGFloat(width), height: CGFloat(height)))
            return context.makeImage()
        }() else { throw PhotoFeatureExtractionError.imageResizingFailed }
        return output
    }

    private func raster(_ image: CGImage) throws -> [UInt8] {
        let width = image.width, height = image.height
        var pixels = [UInt8](repeating: 0, count: width * height * 4)
        let success = pixels.withUnsafeMutableBytes { buffer -> Bool in
            guard let context = CGContext(
                data: buffer.baseAddress, width: width, height: height, bitsPerComponent: 8,
                bytesPerRow: width * 4, space: CGColorSpaceCreateDeviceRGB(),
                bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue | CGBitmapInfo.byteOrder32Big.rawValue
            ) else { return false }
            context.translateBy(x: 0, y: CGFloat(height))
            context.scaleBy(x: 1, y: -1)
            context.draw(image, in: CGRect(x: 0, y: 0, width: CGFloat(width), height: CGFloat(height)))
            return true
        }
        guard success else { throw PhotoFeatureExtractionError.pixelBufferFailed }
        return pixels
    }

    private func unionBounds(_ boxes: [CGRect], width: Int, height: Int) -> CGRect? {
        guard let first = boxes.first else { return nil }
        let union = boxes.dropFirst().reduce(first) { $0.union($1) }
        let left = max(0, min(width, Int(union.minX * CGFloat(width))))
        let right = max(0, min(width, Int(union.maxX * CGFloat(width))))
        let top = max(0, min(height, Int((1 - union.maxY) * CGFloat(height))))
        let bottom = max(0, min(height, Int((1 - union.minY) * CGFloat(height))))
        return CGRect(x: CGFloat(left), y: CGFloat(top), width: CGFloat(max(0, right - left)), height: CGFloat(max(0, bottom - top)))
    }
}
