# Benign safety-advice diagnostic

On commit `220018deeefd2ebac5eb32c927e2624f8a3c127c`, the shipped offline text detector issued a warning for three authored notices that explicitly tell a person that no PIN entry is needed to receive money or a refund. Its rule policy returned inconclusive on each. Its separate local evidence layer warned on each, and the final text result carried that warning. The existing benign advice control returned inconclusive in all three layers.

This is a local diagnostic, not a release gate, field false-alert rate, or comparison to another app. The samples were authored for development and are not an independent holdout. This record contains only aggregate results. No real calls or audio were tested.

The diagnostic replay used the checked-in model and vocabulary, Android SDK 35, Java 17, and the repository-pinned desktop ONNX Runtime. The existing host test command, `bash tools/test-host-text.sh`, passed unchanged. No model or detector logic changed.

## Next evaluation

Freeze a separate, independently reviewed set before adjusting the detector. Include natural English, Hindi and Hinglish advice, quoted notices, routine payment updates, and examples containing both advice and a later independently adjudicated actionable request. Keep source/speaker/campaign groups disjoint from development. Cover both text-only and authorized ASR paths, and keep raw text or audio out of published aggregate records.

Retain recall and timing on independent risky cases while reducing unnecessary interruptions on independently labeled benign cases. A successful result on these four development fixtures cannot authorize a broad suppression rule or a production accuracy claim. Track abstention and uncertainty separately; inconclusive never means safe. Use the [Saath-only field scoring protocol](FIELD-QUALITY.md) for independently collected calls.
