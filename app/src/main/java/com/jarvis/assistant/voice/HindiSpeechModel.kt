package com.jarvis.assistant.voice

import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import java.io.File

/** Multilingual Whisper tiny using Sherpa-ONNX 1.13.8 OfflineRecognizer (utterance-level). */
object HindiSpeechModel {
    const val URL = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-tiny.tar.bz2"
    const val ENCODER = "tiny-encoder.int8.onnx"
    const val DECODER = "tiny-decoder.int8.onnx"
    const val TOKENS = "tiny-tokens.txt"
    val KEEP_FILES = setOf(ENCODER, DECODER, TOKENS)
    fun dir(context: Context) = File(context.filesDir, "asr-hi")
    fun isInstalled(context: Context): Boolean = isInstalled(dir(context))
    internal fun isInstalled(directory: File): Boolean = KEEP_FILES.all { name ->
        File(directory, name).let { it.isFile && it.length() > 0L }
    }
    internal fun config(directory: File) = OfflineRecognizerConfig(
        featConfig = FeatureConfig(sampleRate = VoiceInput.SAMPLE_RATE, featureDim = 80),
        modelConfig = OfflineModelConfig(
            whisper = OfflineWhisperModelConfig(
                encoder = File(directory, ENCODER).absolutePath,
                decoder = File(directory, DECODER).absolutePath,
                // Empty language enables Whisper multilingual auto-detection, so Hindi + English code-switching is not forced into Hindi tokens.\n                language = "",
                task = "transcribe",
            ),
            tokens = File(directory, TOKENS).absolutePath,
            numThreads = 2,
            modelType = "whisper",
        ),
    )
    fun config(context: Context) = config(dir(context))
}
