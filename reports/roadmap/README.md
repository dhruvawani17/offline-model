# Saath model inventory · 23 December 2026

[Registry](models.json) lists project-relative files, sizes and SHA-256 checksums. Use the project root and local Python environment. The registry includes research inputs and source files. It is not a packaging list. Cached weights stay under `.local-build/ml` and are excluded from Git.

| Component | Current role | Evidence and remaining work |
|---|---|---|
| SpeechBrain ECAPA | 107-label language identification | Existing app assets. A language label does not establish transcription support. |
| Silero | Optional speech gating | Six fixture checks passed. Measure missed speech before switching defaults. |
| IndicConformer | Hindi, Marathi, Tamil, Telugu, Gujarati, Bengali, Kannada, Malayalam | Eight CPU probes passed with vocabulary masking. Benchmark mixed speech and select one pack at a time. |
| Whisper base int8 | Existing fallback ASR | Graphs loaded. Measure latency and transcription errors per language. |
| MuRIL | Training teacher and local adapter | Synthetic finite embedding check. Keep off phones. |
| Distilled transformer | Existing intent classifier | Load verified. Needs end-to-end ASR error testing. |
| [Dhwani](dhwani.md) | Optional 64-bit system debug voice diagnostic | Replaces standalone AASIST. The [v31 results](../v31/test.json) are historical. |
| [Quantized image detector](https://huggingface.co/onnx-community/Deep-Fake-Detector-v2-Model-ONNX) | Independent frames via [FFmpeg runner](../../ml/roadmap_frames.py) | Three synthetic frames only. Needs faces, temporal evaluation and genuine videos before any video warning. |
| [URL model](../../ml/roadmap_url.py) | Logistic classifier on 17 local URL features | [Metrics and threshold](url.json). Phishing only. Test fresh domains and Indian payment links. |
| [Tesseract fast](https://github.com/tesseract-ocr/tessdata_fast) | 13 language packs, English plus 12 Indian languages | All loaded. Synthetic English and Hindi lines matched. Needs Android OCR engine and screenshot tests. |
| Conversation risk | Existing Java session and history logic | Separate State28 prefix regression checks cover consistency. No newly trained conversation model. |

## Reproduce locally

Run `.local-build/venv/bin/python ml/roadmap.py` to check files offline. Append `--smoke` to load each ONNX graph and run synthetic IndicConformer inputs. Only explicit `--fetch` restores missing public Dhwani, OCR, vision and URL training inputs. Changed content is rejected, including newer public suffix lists. Missing pre-existing or trained files still fail verification. This does not recreate a full cache from a clean checkout.

Use `ml/sources.py teacher asr` with the local Python environment for the existing teacher and ASR workflow. Run `ml/roadmap_url.py` to fit and export the URL model from cached inputs. Use `ml/roadmap_frames.py path/to/local.mp4` with FFmpeg for up to 30 sampled frames at one per second. Scores are uncalibrated. The v31 evaluation requires the original local split and cached features for `ml/voice31.py test`. Keep these private. Do not tune on the reported test sets.

## Data provenance

URL training derived from [PhiUSIIL](https://archive.ics.uci.edu/dataset/967/phiusiil+phishing+url+dataset) by Arvind Prasad and Shalini Chandra, CC BY 4.0. Removed 425 duplicates, extracted string features without visiting links and grouped domains using the [Public Suffix List](https://publicsuffix.org/). Vision conversion by onnx-community from prithivMLmods. Preserve the downloaded model card and OCR license.

Voice research used [Google FLEURS](https://huggingface.co/datasets/google/fleurs), [MUCS-Hinglish](https://huggingface.co/datasets/dianavdavidson/MUCS-Hinglish), [Hansda Maya2](https://huggingface.co/datasets/Hansda/hindi-maya2-ishwari-20h) and [MULTISpoof](https://huggingface.co/datasets/purdueviperlab/MULTISpoof) by M. Risques, K. Bhagtani, A. K. S. Yadav and E. J. Delp, including [Multilingual LibriSpeech](https://www.openslr.org/94/) by Vineel Pratap et al. Verify underlying rights, model licenses and redistribution terms before commercial release. No raw recordings in this report.
