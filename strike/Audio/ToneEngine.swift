import AVFoundation
import LumveroCore

/// Spec 16. Noise plus a filter envelope. No sample files.
final class ToneEngine {
    private let engine = AVAudioEngine()
    private let source: AVAudioSourceNode
    private var cursor: Int = 0
    private var recipe = ToneTable.recipe("rifle")
    private var playing = false

    init() {
        let format = AVAudioFormat(
            commonFormat: .pcmFormatFloat32, sampleRate: 22050, channels: 1, interleaved: false
        )
        source = AVAudioSourceNode(format: format) { [weak self] _, _, frameCount, audio in
            guard let self, let buffer = audio.pointee.mBuffers.mData else { return noErr }
            let samples = buffer.assumingMemoryBound(to: Float.self)
            for frame in 0..<Int(frameCount) {
                samples[frame] = self.sample()
            }
            return noErr
        }
        engine.attach(source)
        engine.connect(source, to: engine.mainMixerNode, format: format)
    }

    func start() {
        guard !engine.isRunning else { return }
        try? engine.start()
    }

    func stop() { engine.stop() }

    func play(_ key: String) {
        recipe = ToneTable.recipe(key)
        cursor = 0
        playing = true
        start()
    }

    private func sample() -> Float {
        guard playing else { return 0 }
        let total = max(recipe.milliseconds * 22, 1)
        if cursor >= total {
            playing = false
            return 0
        }
        let phase = Float(cursor) / Float(total)
        let envelope = (1 - phase) * Float(recipe.decay) / 140
        let noise = Float.random(in: -1...1) * Float(recipe.noise) / 100
        let tone = sin(Float(cursor) * Float(recipe.tone) / 800) * 0.2
        cursor += 1
        return (noise + tone) * envelope
    }
}
