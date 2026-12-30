"""Offline URL-only research baseline. Never resolve, fetch or log dataset URLs."""
import csv
import hashlib
import io
import json
import math
import re
import zipfile
from pathlib import Path
from urllib.parse import urlsplit

import numpy as np
import onnx
import onnxruntime as ort
from scipy.sparse import csr_matrix
from onnx import helper as h, numpy_helper as nh, TensorProto as T
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import confusion_matrix
from sklearn.preprocessing import StandardScaler

ROOT = Path(__file__).resolve().parents[1]
DATA = ROOT / ".local-build/ml/roadmap/url"
REPORT = ROOT / "reports/roadmap"
NAMES = ["log_length", "log_host_length", "dots", "longest_label", "host_digits",
         "host_hyphens", "at", "percent", "query", "equals", "ampersand", "slashes",
         "digits", "non_ascii", "punycode", "ipv4", "credentials"]


def parse(text):
    try:
        address = urlsplit(text if "://" in text else "//" + text)
        host = (address.hostname or "").lower().rstrip(".").encode("idna").decode()
    except (ValueError, UnicodeError):
        return None
    if not host or address.scheme not in ("", "http", "https"):
        return None
    tail = address.path + address.query + address.fragment
    return host, [math.log1p(len(text)), math.log1p(len(host)), host.count("."),
                  max(map(len, host.split("."))), sum(c.isdigit() for c in host),
                  host.count("-"), text.count("@"), text.count("%"), len(address.query),
                  tail.count("="), tail.count("&"), address.path.count("/"),
                  sum(c.isdigit() for c in text), int(not text.isascii()), int("xn--" in host),
                  int(bool(re.fullmatch(r"(?:[0-9]{1,3}\.){3}[0-9]{1,3}",host))),
                  int(address.username is not None)]


def domain(host, rules):
    parts = host.split(".")
    if ":" in host or all(x.isdigit() for x in parts):
        return host
    suffix = 1
    for i in range(len(parts)):
        name = ".".join(parts[i:])
        if "!" + name in rules:
            return name
        if name in rules or "*." + ".".join(parts[i+1:]) in rules:
            suffix = len(parts)-i
            break
    return ".".join(parts[-suffix-1:])


def export(model, scaler):
    w = (model.coef_[0]/scaler.scale_).astype("float32")[:,None]
    bias = (model.intercept_ - (scaler.mean_ * w[:,0]).sum()).astype("float32")
    graph = h.make_graph([h.make_node("Gemm", ["features","W","B"], ["logit"]),
                          h.make_node("Sigmoid", ["logit"], ["phishing"])], "SaathUrl",
                         [h.make_tensor_value_info("features",T.FLOAT,[None,len(NAMES)])],
                         [h.make_tensor_value_info("phishing",T.FLOAT,[None,1])],
                         [nh.from_array(w,"W"),nh.from_array(bias,"B")])
    net = h.make_model(graph,opset_imports=[h.make_opsetid("",17)],ir_version=9)
    onnx.checker.check_model(net)
    onnx.save(net, DATA/"url.onnx")
    return ort.InferenceSession(str(DATA/"url.onnx"), providers=["CPUExecutionProvider"])


def main():
    rules = {s.encode("idna").decode() for s in (DATA/"public_suffix_list.dat").read_text().splitlines()
             if s and not s.startswith("//")}
    assert domain("x.bank.co.in",rules) == "bank.co.in"
    rows, labels, buckets, seen = [], [], [], set()
    skipped = duplicates = 0
    with zipfile.ZipFile(DATA/"uci.zip") as z, z.open("PhiUSIIL_Phishing_URL_Dataset.csv") as f:
        for record in csv.DictReader(io.TextIOWrapper(f,encoding="utf-8-sig")):
            text = record["URL"].strip()
            if text in seen:
                duplicates += 1
                continue
            seen.add(text)
            parsed = parse(text)
            if not parsed:
                skipped += 1
                continue
            host, features = parsed
            group = domain(host,rules)
            buckets.append(int(hashlib.sha256(group.encode()).hexdigest(),16)%10)
            rows.append(features)
            labels.append(1-int(record["label"]))
    x, y = np.asarray(rows,dtype="float32"), np.asarray(labels)
    bucket = np.asarray(buckets)
    train, val, test = bucket < 8, bucket == 8, bucket == 9
    scaler = StandardScaler().fit(x[train])
    # Sparse multiplication avoids local Accelerate matmul warnings.
    model = LogisticRegression(max_iter=500).fit(csr_matrix(scaler.transform(x[train])),y[train])
    sess = export(model,scaler)
    if not np.isfinite(model.coef_).all() or not np.isfinite(model.intercept_).all():
        raise ValueError("Invalid trained parameters")
    def scores(mask):
        p = sess.run(None, {"features":x[mask]})[0].ravel()
        # Independently check the runtime against a float64 sum without BLAS.
        from scipy.special import expit
        z = scaler.transform(x[mask].astype("float64"))
        ref = expit((z * model.coef_[0]).sum(axis=1) + model.intercept_[0])
        if not np.isfinite(p).all():
            raise ValueError("Invalid ONNX predictions")
        np.testing.assert_allclose(p,ref,atol=1e-5,equal_nan=False)
        return p
    threshold = float(np.quantile(scores(val)[y[val]==0],.99,method="higher"))
    tn,fp,fn,tp = map(int,confusion_matrix(y[test], scores(test)>threshold).ravel())
    report = dict(features=NAMES, train=int(train.sum()),validation=int(val.sum()),test=int(test.sum()),
                  skipped=skipped,duplicates=duplicates,threshold=threshold,comparison="strictly greater",
                  tn=tn,fp=fp,fn=fn,tp=tp,recall=tp/(tp+fn),precision=tp/(tp+fp),
                  accuracy=(tp+tn)/(tp+tn+fp+fn),false_positive_rate=fp/(tn+fp),
                  source="PhiUSIIL, Prasad and Chandra, UCI 967, CC BY 4.0",
                  split="SHA256 registrable domain modulo 10, buckets 8 validation and 9 test",
                  scope="Research only. Single corpus, no estimate of field performance.")
    REPORT.mkdir(exist_ok=True,parents=True)
    (REPORT/"url.json").write_text(json.dumps(report,indent=2)+"\n")
    print(report)


if __name__=="__main__":
    main()
