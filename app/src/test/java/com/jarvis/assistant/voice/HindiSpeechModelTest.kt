package com.jarvis.assistant.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HindiSpeechModelTest {
    @Test fun configTargetsSherpaOfflineWhisperHindiInt8Files() {
        val config = HindiSpeechModel.config(File("/tmp/jarvis-hindi-model"))
        assertEquals("whisper", config.modelConfig.modelType)
        assertEquals("", config.modelConfig.whisper.language)
        assertEquals("transcribe", config.modelConfig.whisper.task)
        assertTrue(config.modelConfig.whisper.encoder.endsWith(HindiSpeechModel.ENCODER))
        assertTrue(config.modelConfig.whisper.decoder.endsWith(HindiSpeechModel.DECODER))
        assertTrue(config.modelConfig.tokens.endsWith(HindiSpeechModel.TOKENS))
        assertEquals(2, config.modelConfig.numThreads)
    }
    @Test fun exposesIndiaMarketHinglishContextHints() {
        assertTrue(HindiSpeechModel.CONTEXT_HINTS.contains("YouTube"))
        assertTrue(HindiSpeechModel.CONTEXT_HINTS.contains("WhatsApp"))
        assertTrue(HindiSpeechModel.CONTEXT_HINTS.contains("kholo"))
        assertTrue(HindiSpeechModel.CONTEXT_HINTS.contains("message bhejo"))
    }
    @Test fun installationRequiresEveryNonEmptyModelAsset() {
        val directory = createTempDir()
        try {
            HindiSpeechModel.KEEP_FILES.forEach { File(directory, it).writeText("model") }
            assertTrue(HindiSpeechModel.isInstalled(directory))
            File(directory, HindiSpeechModel.TOKENS).writeText("")
            assertTrue(!HindiSpeechModel.isInstalled(directory))
        } finally {
            directory.deleteRecursively()
        }
    }
    @Test fun usesOfficialMultilingualWhisperTinyArchive() {
        assertTrue(HindiSpeechModel.URL.endsWith("/sherpa-onnx-whisper-tiny.tar.bz2"))
        assertEquals(setOf("tiny-encoder.int8.onnx", "tiny-decoder.int8.onnx", "tiny-tokens.txt"), HindiSpeechModel.KEEP_FILES)
    }
}
