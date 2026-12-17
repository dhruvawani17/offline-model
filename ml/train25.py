"""Fit a lab-only variant. Keep previous staged results intact."""

from train24 import train

if __name__ == "__main__":
    for run in ("first-fit", "lower-weight", "model"):
        train("v25", run)
