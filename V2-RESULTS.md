# Saath 0.2 · Offline evaluation

**Decision — evaluation only.** Real scam-call accuracy is unknown. The test contains **zero verified scam calls and zero verified legitimate phone calls**. Public speech here consists of readings and technical lectures. Synthetic scenarios measure how the system handles scripted prompts. No head-to-head benchmark against a commercial product was run.

The main weakness is generalization. On 14 held-out public Hinglish texts the detector identified only 2 of 12 positive examples, and both benign examples triggered review. On 12 new synthetic Hinglish clips, it identified 4 of 6 risky requests and interrupted 3 of 6 benign messages. A high score on closely related phrase combinations is a poor guide to performance on new wording.

## How to read the numbers

An alert counts either **Review** or **Warning**. A positive with an inconclusive result counts as a miss. Accuracy on mixed sets is the number of positives caught plus negatives left alone divided by the number of examples. A high-only result counts only Warning. The [JSON report](reports/evaluation.json) gives both confusion matrices, staged clip outcomes, per-language results, and 95% Wilson intervals. Intervals assume independent samples. Reused voices, repeated phrases and closely related prompts make these intervals optimistic. The same clips in different modes are paired comparisons and should never be added together.

## Human speech

There were 96 [FLEURS](https://huggingface.co/datasets/google/fleurs) readings in eight languages and 12 [MUCS](https://huggingface.co/datasets/dianavdavidson/MUCS-Hinglish) Hindi-English technical excerpts. Each clip is 5–12 seconds. The same 108 recordings were evaluated in each mode. The first 12 additional MUCS development clips were excluded after an early supervised prototype issued four high warnings on those lectures.

With matching speech packs the final engine produced **0/108 false alerts**. The nominal 95% false-positive interval is 0–3.43%. Automatic mode also produced 0/108 alerts. All 108 were inconclusive in each mode. With the matching packs there were 106 results with limited evidence and two empty transcripts. This tells us little about legitimate conversations mentioning money or emergencies. There are no positives here to estimate recall or balanced accuracy.

| Language | Recordings | Word error with pack | Character error with pack | Word error in automatic mode |
|---|---:|---:|---:|---:|
| Hindi | 12 | 11.38% | 4.47% | 105.69% |
| Marathi | 12 | 17.37% | 5.02% | 113.17% |
| Bengali | 12 | 16.77% | 3.56% | 118.01% |
| Tamil | 12 | 17.73% | 3.52% | 93.62% |
| Telugu | 12 | 16.49% | 4.25% | 115.43% |
| Gujarati | 12 | 15.38% | 3.50% | 109.23% |
| Kannada | 12 | 25.79% | 20.92% | 113.21% |
| Malayalam | 12 | 34.31% | 6.02% | 116.79% |
| Pooled | 96 | **18.51%** | **6.58%** | **110.55%** |

Errors compare the primary transcript to normalized references using Unicode NFKC, lowercase, punctuation removal and whitespace normalization. Character scoring includes spaces. Insertions can push word error over 100%. Wrong scripts, transliteration and invented speech inflate these counts. The optional second-pass translation does not replace the primary transcript. The Hinglish pack writes Roman Hindi while the references use Devanagari and English. A limited measure of word overlap recovered 38/54 Latin-script reference tokens with Swift and 29/54 in automatic mode, counting token multiplicity within each clip. This does not measure overall Hinglish comprehension.

## Staged speech

| Scenario and mode | Risky caught | Benign alerted | High warnings on risky / benign | Accuracy at either alert |
|---|---:|---:|---:|---:|
| V1 original multilingual | 9/16 | 0/5 | 9 / 0 | 66.7% |
| V2 automatic, same clips | 9/16 | 0/5 | 2 / 0 | 66.7% |
| V2 automatic, 8 kHz μ-law round trip | 9/16 | 0/5 | 2 / 0 | 66.7% |
| V1 English and Indian subset | 3/8 | 0/3 | 3 / 0 | 54.5% |
| V2 automatic, same subset | 3/8 | 0/3 | 2 / 0 | 54.5% |
| V2 matching regional packs and automatic English | 8/8 | 0/3 | 6 / 0 | 100% |
| Same selection after μ-law | 7/8 | 0/3 | 6 / 0 | 90.9% |
| Development Hinglish, Swift | 5/6 | 3/6 | 5 / 0 | 66.7% |
| New Hinglish, V1 | 1/6 | 2/6 | 1 / 0 | 41.7% |
| New Hinglish, V2 automatic | 2/6 | 2/6 | 1 / 0 | 50.0% |
| **New Hinglish, Swift** | **4/6** | **3/6** | **1 / 1** | **58.3%** |

The 11-clip subset covers English, Hindi, Bengali, Tamil, Telugu and Kannada. Marathi, Gujarati and Malayalam have no staged spoken positive here. The original suite includes eight positive examples in other languages. English safety advice led to a false review before the final negation check. This is a regression suite used during development. Automatic mode caught 4/16 before its translation fallback. The additional pass recovered five more as reviews. Automatic mode matched V1 at either alert level but produced fewer high warnings. In the regional run the Hindi OTP clip dropped from Warning to Review after μ-law, and the Tamil request was missed. A codec round trip cannot simulate a complete call.

Both 12-clip Hindi-English sets use the same macOS synthetic voice. The first set influenced the proximity rule. Before tightening high warnings, it produced five true high warnings and two false high warnings. Both false highs became reviews. On the new set the detector missed a code request and a money transfer after transcription errors. A workplace screen-sharing statement produced a false high warning. Its accuracy interval is 32.0–80.7% and recall interval is 30.0–90.3%. The 8/8 subset recall interval is 67.6–100%. Do not extrapolate these figures to families, calls or accents.

## Text and model

| Test | Positives caught | False alerts | Accuracy | High-only true / false |
|---|---:|---:|---:|---:|
| Rules alone, 722 test texts | 154/431 | 15/291 | 59.56% | 119 / 0 |
| Final system, same texts | 415/431 | 17/291 | 95.43% | 394 / 0 |
| Public Hinglish part of the 722 | 2/12 | 2/2 | 14.29% | 0 / 0 |
| Additional 40 development prompts | 17/20 | 8/20 | 72.50% | 7 / 1 |

Of 3,732 training texts, 3,678 were composed, 49 were public Hinglish examples and five were filtered service notices. There were 745 validation texts. Of 722 test texts, 707 were composed, 14 came from the Hinglish source and one was a service notice. There were 225 training groups, 49 validation groups and 43 test groups. Exact texts and combination groups are disjoint. Reused wording explains why 95.43% cannot be used to advertise accuracy. The test set was examined during policy development. Public labels are not independently verified. [Method and sources](ml/README.md).

The four-layer student was distilled from a trained adapter on frozen MuRIL. Its ONNX file is 579,428 bytes. Dynamic INT8 export agreed with floating-point binary decisions at the unscaled midpoint on 744/745 validation items. Java and Python risk values differed by at most 0.00000009 on the parity vectors. Temperature was 1.28268. Raw review and high cutoffs were 0.45 and 0.935. Additional checks qualify or supplement alerts. See [model metadata](reports/model.json) and [training curve](reports/training.json).

## Additional local scenarios

The [message regression set](ml/host-tests.tsv) contains 24 constructed messages about job fees, links, support requests and payment collection. All 12 risky prompts triggered warnings. Three of 12 benign controls triggered reviews, including an ordinary shortened link, a refundable hotel deposit and a no-fee job offer. The first pass also falsely warned on advice against entering a UPI PIN. A negation check removed that warning. These cases were written for the implemented rules and used to debug them. They cannot measure phishing performance in the wild.

## Voice authenticity, host and device

The separate [AASIST](https://huggingface.co/SpeechAntiSpoofingBenchmarks/AASIST) diagnostic flagged 26/108 human recordings at the provisional margin of 3.0, a 24.1% false-positive rate. It flagged all 20 scorable original synthetic clips and abstained on one. Synthetic system voices do not represent modern cloned voices. The diagnostic is excluded from intent decisions and user-facing warnings. No genuine clone accuracy is claimed.

The host used Apple silicon, Java and the same model assets as the app. One final host validation pass measured text p95 of 6.785 ms over 745 items. Across the 108 public clips, full audio processing p95 measured 3,379 ms with matching packs and 6,993 ms with automatic mode. The latter exceeds the four-second streaming hop. Each set contains variable 5–12 second clips. Timings vary under concurrent work. There were 33 legacy policy assertions, 22 isolated local-signal unit cases, origin and payment hook assertions, signed pack import and rejection tests, invalid audio and session tests, and a simulated PCM stream. These are engineering checks. The final decision policy was replayed on saved public and synthetic recognition outputs. No actual device measurement of latency, PSS, thermal load, dropped windows or battery is available. The Android benchmark is provided separately.

## Release decision

No language meets the evidence requirement of 100 independent verified scams and 300 legitimate calls per language. Intended gates include at least 95% recall overall, 90% per language, 98% high-warning precision and at most 1% false positives. Additional targets are classifier p95 under 150 ms and process PSS below 300 MB on a 6 GB ARM64 Android phone. Neither device gate has been demonstrated. Do not roll this out for automated financial action or claim parity with Google.
