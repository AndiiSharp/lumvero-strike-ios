import AVFoundation
import Foundation
import LumveroCore
import os

private struct ToneCursor {
    var recipe = ToneTable.recipe("rifle")
    var cursor = 0
    var playing = false

    mutating func next() -> Float {
        guard playing else { return 0 }
        let total = max(recipe.milliseconds * 22, 1)
        if cursor >= total {
            playing = false
            return 0
        }
        let phase = Float(cursor) / Float(total)
        let envelope = (1 - phase) * Float(recipe.decay) / 140.0
        let noise = Float.random(in: -1...1) * Float(recipe.noise) / 100.0
        let tone = sin(Float(cursor) * Float(recipe.tone) / 800.0) * 0.2
        cursor += 1
        return (noise + tone) * envelope
    }
}

/// Spec 16. Noise plus a filter envelope. No sample files.
final class ToneEngine: @unchecked Sendable {
    private let engine = AVAudioEngine()
    private let state = OSAllocatedUnfairLock(initialState: ToneCursor())
    private var attached = false

    init() {
        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.ambient, options: [.mixWithOthers])
        try? session.setActive(true)
        guard let format = AVAudioFormat(
            commonFormat: .pcmFormatFloat32, sampleRate: 22_050, channels: 1, interleaved: false
        ) else { return }
        let cursor = state
        let source = AVAudioSourceNode(format: format) { _, _, frameCount, audio in
            guard let buffer = audio.pointee.mBuffers.mData else { return noErr }
            let samples = buffer.assumingMemoryBound(to: Float.self)
            for frame in 0..<Int(frameCount) {
                samples[frame] = cursor.withLock { $0.next() }
            }
            return noErr
        }
        engine.attach(source)
        engine.connect(source, to: engine.mainMixerNode, format: format)
        engine.mainMixerNode.outputVolume = 0.45
        attached = true
    }

    func stop() { engine.stop() }

    func play(_ key: String) {
        guard attached else { return }
        state.withLock { cursor in
            cursor.recipe = ToneTable.recipe(key)
            cursor.cursor = 0
            cursor.playing = true
        }
        guard !engine.isRunning else { return }
        try? engine.start()
    }
}
