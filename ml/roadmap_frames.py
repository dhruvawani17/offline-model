"""Local research only. Independent frame scores, no video authenticity verdict."""
from pathlib import Path
import json
import subprocess
import sys

import numpy as np
import onnxruntime as ort

VISION = Path(__file__).resolve().parents[1]/".local-build/ml/roadmap/vision"


def frames(path):
    video = Path(path).resolve(strict=True)
    if not video.is_file() or video.suffix.lower() not in {".mp4",".mov",".m4v",".mkv",".webm"}:
        raise ValueError("Expected a local video file")
    # Restrict input demuxers and protocols. No audio, external links or frame files.
    command = ["ffmpeg","-nostdin","-v","error","-protocol_whitelist","file",
               "-format_whitelist","mov,matroska,webm","-i",str(video),"-an","-sn","-dn",
               "-vf","fps=1,scale=224:224:flags=bilinear","-frames:v","30",
               "-pix_fmt","rgb24","-f","rawvideo","pipe:1"]
    raw = subprocess.run(command,check=True,stdout=subprocess.PIPE,timeout=60).stdout
    if not raw:
        raise ValueError("No sampled frames")
    return np.frombuffer(raw,dtype=np.uint8).reshape(-1,224,224,3)


def score(path):
    labels = json.loads((VISION/"config.json").read_text())["id2label"]
    if labels["1"] != "Deepfake":
        raise ValueError("Unexpected label mapping")
    opts = ort.SessionOptions()
    opts.intra_op_num_threads = 2
    session = ort.InferenceSession(str(VISION/"model_uint8.onnx"),opts,providers=["CPUExecutionProvider"])
    for i, frame in enumerate(frames(path)):
        x = frame.transpose(2,0,1)[None].astype(np.float32)/127.5-1
        logits = session.run(None,{session.get_inputs()[0].name:x})[0]
        if logits.shape != (1,2) or not np.isfinite(logits).all():
            raise ValueError("Invalid classifier output")
        p = np.exp(logits[0]-logits.max())
        yield {"sample":i,"uncalibrated_frame_score":float(p[1]/p.sum())}


if __name__ == "__main__":
    print(json.dumps(list(score(sys.argv[1]))))
