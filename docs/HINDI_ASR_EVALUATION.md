# Hindi offline speech-recognition evaluation

## Current implementation

- Hindi/English speech output uses Android System TTS by default; it does not need a cloud voice API key.
- In Online/Auto mode, Hindi/Hinglish input uses Android's regular speech-recognition service.
- In Offline mode, Jarvis now requests Android's on-device recognizer only. It does not fall back to a network recognizer. The Hindi offline language pack must be installed in Android speech-service settings.
- The sherpa-onnx model currently bundled for streaming command recognition is English-only.

## Candidate for a bundled Hindi model

Candidate: AI4Bharat IndicConformer Hindi CTC exported for sherpa-onnx.

- Model card: https://huggingface.co/daxpatel235/sherpa-onnx-indicconformer-hi-ctc-int8
- The published model card lists an int8 ONNX model of 137,507,239 bytes and a small token file, with MIT licensing for the AI4Bharat model.
- The model card demonstrates OfflineRecognizer.from_nemo_ctc; the Android Kotlin API uses OfflineRecognizer with OfflineNemoEncDecCtcModelConfig.
- This is a non-streaming/offline recognizer. It cannot be dropped into the current OnlineRecognizer streaming pipeline by changing a URL.

## Integration work required before release

1. Add an independently downloadable Hindi model pack with pinned URLs, SHA-256 checksums, resumable downloads, and safe cleanup.
2. Integrate the NeMo CTC offline recognizer into a bounded utterance buffer. Preserve wake-word pre-roll and command silence detection.
3. Keep the existing English streaming recognizer and the Android on-device recognizer as independent options.
4. Define behavior for partial transcripts, barge-in, stop commands, and commands longer than the supported buffer.
5. Test CPU threads, peak memory, model load time, decoding latency, and battery on the MT2111 Android 14 device.
6. Evaluate at least 50 Hindi commands and 50 mixed Hindi-English commands, including app names, contacts, numbers, and background noise. Measure command success, not only word error rate.
7. Do not claim Hindi offline recognition is generally supported until the model passes the real-device acceptance matrix.

## Alternative to evaluate

https://huggingface.co/parismitaglobalsolutions/indicconformer-sherpa-onnx

This community package documents Android Kotlin usage and additional Hinglish exports. Its model sizes, license chain, and real-device behavior must be reviewed before selecting it over the smaller Hindi-only candidate.
