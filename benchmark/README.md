# Saath vs built-in Pixel detection

**No head-to-head trials recorded.** An empty paired.csv gives a null result. The fixture in test_paired.py verifies the calculator only.

## Collect a pair

Use consenting adult testers, fictional scenarios and a controlled test number. Use no real PINs, funds or banking credentials. Keep recordings and identifiers out of this ledger. Google documents [Phone app eligibility, opt-in, SIM and location conditions](https://support.google.com/phoneapp/answer/15654065?hl=en-in). Check actual activation for each trial, including the audible notice, phone model, version and language support. In India the cited help page lists eligible Pixel 9 and later devices and specifically limits Pixel 9a and Pixel 10a to the US. Treat the feature state as unknown if there is no confirmation. The Gemini API is ineligible.

Before testing, freeze independent scenario IDs, target labels, languages, audio conditions and the alert window. Include English, Hinglish, Hindi and Marathi, new fraud topics, routine financial conversations, family emergencies, noisy audio and quiet audio. Have a fluent reviewer verify the label and naturalness. Use one independent group per speaker and scenario family in a given analysis. Keep repeat recordings or alternate conditions in a separate sensitivity analysis. Counterbalance order. Match speech, level, call path and timing. Saath requires a host with authorized PCM access. A local file check and a carrier call have different audio paths. Record that difference and do not pool unlike conditions.

Use a private copy of paired.csv. One row per controlled pair. Target 1 means a risky request and 0 means legitimate. Enter yes, no, unsupported or unknown in both active columns. When active, enter none, review or warning and the elapsed milliseconds from speech start to the first alert. Leave delay empty for none. Leave both result fields empty when inactive. Do not put transcripts, phone numbers or personal account data here. Run the following commands from the repository.

```sh
python3 benchmark/test_paired.py
python3 benchmark/paired.py benchmark/paired.csv
```

The script counts excluded trials and evaluates pairs where both detectors were active. Both alert levels count. It reports confusion counts, recall, precision, false positives, discordant outcomes, a two-sided exact McNemar test and median delay difference for jointly detected positives only. Negative delay means Saath alerted sooner. Joint delay excludes misses, so present it beside recall. Review strata separately. No inference about either product is warranted without sufficient independent cases and verified activation.
