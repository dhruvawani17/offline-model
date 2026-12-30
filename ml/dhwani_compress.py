"""Offline weight-only INT4 candidate, ORT 1.22.0. Preserve the classification head."""
from pathlib import Path
import hashlib
import logging
import onnx
from onnxruntime.quantization.matmul_nbits_quantizer import MatMulNBitsQuantizer

root = Path(__file__).resolve().parents[1] / '.local-build/ml/dhwani'
src = root / 'best_model.onnx'
with src.open('rb') as f:
    assert hashlib.file_digest(f,'sha256').hexdigest() == 'd1c232bf4d7990526804b375c15804c0ee4e9b566478b908c5a57431491b7342'
logging.disable(logging.INFO)
model = onnx.load(src)
exclude = [n.name for n in model.graph.node if n.op_type=='MatMul' and not n.name.startswith('/ssl_model/')]
q = MatMulNBitsQuantizer(model, block_size=32, is_symmetric=True, nodes_to_exclude=exclude)
q.process()
output = root / 'dhwani-q4.onnx'
m = q.model.model
count = sum(n.op_type=='MatMulNBits' for n in m.graph.node)
print(count,flush=True)
assert count >=144
onnx.save(m,output)
onnx.checker.check_model(str(output))
print(output.stat().st_size)
