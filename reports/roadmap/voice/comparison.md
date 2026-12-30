# Held-out speech results

See [method and limitations](README.md). Percentages exclude abstentions. Timings are milliseconds per native window. Memory is peak process RSS in MiB.

| Model | Threshold | Validation FP | Accuracy | Human FP | TTS detected | p50 | p95 | RSS |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| [Dhwani](dhwani.json) | [2.34412](dhwani-calibration.json) | 2/40 (5.0%) | 77.4% | 10/60 (16.7%) | 46/64 (71.9%) | 1814.1 | 2851.1 | 1473.8 |
| [Dhwani INT4](q4.json) | [2.00432](q4-calibration.json) | 1/40 (2.5%) | 77.4% | 10/60 (16.7%) | 46/64 (71.9%) | 1478.3 | 2788.4 | 610.9 |
| [AASIST](aasist.json) | [14.58227](aasist-calibration.json) | 0/40 (0.0%) | 70.2% | 0/60 (0.0%) | 27/64 (42.2%) | 287.6 | 359.8 | 372.9 |
| [AASIST v31](v31.json) | [3.77765](v31-calibration.json) | 0/40 (0.0%) | 68.5% | 4/60 (6.7%) | 29/64 (45.3%) | 315.8 | 430.1 | 98.5 |

Every model scored 124/128 clips. Two Hindi and two Hinglish human clips were gated out.

| Model | Hindi human FP | Hinglish human FP | Hindi TTS detected | Hinglish TTS detected |
|---|---:|---:|---:|---:|
| Dhwani | 0/30 (0.0%) | 10/30 (33.3%) | 14/32 (43.8%) | 32/32 (100.0%) |
| Dhwani INT4 | 0/30 (0.0%) | 10/30 (33.3%) | 14/32 (43.8%) | 32/32 (100.0%) |
| AASIST | 0/30 (0.0%) | 0/30 (0.0%) | 0/32 (0.0%) | 27/32 (84.4%) |
| AASIST v31 | 0/30 (0.0%) | 4/30 (13.3%) | 29/32 (90.6%) | 0/32 (0.0%) |

## Previous margin of 3 on the same test clips

| Model | Accuracy | Human FP | TTS detected |
|---|---:|---:|---:|
| Dhwani | 75.8% | 6/60 (10.0%) | 40/64 (62.5%) |
| Dhwani INT4 | 76.6% | 6/60 (10.0%) | 41/64 (64.1%) |
| AASIST | 74.2% | 22/60 (36.7%) | 54/64 (84.4%) |
| AASIST v31 | 69.4% | 4/60 (6.7%) | 30/64 (46.9%) |
