"""Tile the AASIST convolution front end. Keep the full temporal attention graph."""
from pathlib import Path
import copy
import numpy as np
import onnx
from onnx import helper as h, TensorProto as T, numpy_helper as nh

root = Path(__file__).resolve().parents[1]
source = root / "detector/src/main/assets/aasist.onnx"
output = root / ".local-build/voice-lite/voice.onnx"


def build():
    m = onnx.load(source)
    g = m.graph
    prefix = copy.deepcopy(list(g.node[:27]))
    tail = list(g.node[27:])
    cut = prefix[-1].output[0]
    assert cut == "/net/encoder/encoder.2/encoder.2.0/mp/MaxPool_output_0"
    # Four stride-3 pools. A pooled column needs 78 samples of left context
    # (two radius-one convolutions at each of strides 3, 9, 27). On the
    # right include the initial filter's 128 samples as well as the halo.
    stride, width = 81, 15
    starts, ends, trims = [], [], []
    for i in range(0, 795, width):
        left = max(i - 1, 0)
        starts.append([left * stride])
        ends.append([min(64600, (i + width + 1) * stride + 128)])
        trims.append([i - left])
    constants = {"lo": starts, "hi": ends, "trim": trims, "stop": np.array(trims)+width,
                 "axis1": [1], "axis3": [3], "count": 795//width,
                 "newshape": [1,64,23,795]}
    for name, value in constants.items():
        g.initializer.append(nh.from_array(np.array(value, dtype=np.int64),name))
    g.initializer.append(nh.from_array(np.array(True),"keep"))
    nodes = [h.make_node("Gather",[name,"idx"],[name+"_i"]) for name in ("lo","hi","trim","stop")]
    nodes.append(h.make_node("Slice",["wav","lo_i","hi_i","axis1"],["piece"]))
    for n in prefix:
        for j,x in enumerate(n.input):
            if x == "wav": n.input[j] = "piece"
    prefix[-1].output[0]="padded"
    nodes += prefix
    nodes += [h.make_node("Slice",["padded","trim_i","stop_i","axis3"],["tile"]),
              h.make_node("Identity",["cond"],["again"])]
    v=h.make_tensor_value_info
    body=h.make_graph(nodes,"tiles",[v("idx",T.INT64,[]),v("cond",T.BOOL,[])],
        [v("again",T.BOOL,[]),v("tile",T.FLOAT,[1,64,23,width])])
    del g.node[:]
    del g.value_info[:]
    g.input[0].type.tensor_type.shape.dim[0].dim_value=1
    g.node.extend([h.make_node("Loop",["count","keep"],["scan"],body=body),
                   h.make_node("Transpose",["scan"],["ordered"],perm=[1,2,3,0,4]),
                   h.make_node("Reshape",["ordered","newshape"],[cut])]+tail)
    onnx.checker.check_model(m)
    output.parent.mkdir(exist_ok=True,parents=True)
    onnx.save(m,output)


if __name__=="__main__":
    import onnxruntime as ort
    build()
    cfg=ort.SessionOptions()
    cfg.intra_op_num_threads=1
    cfg.enable_cpu_mem_arena=False
    sessions=[ort.InferenceSession(str(p),cfg,providers=["CPUExecutionProvider"]) for p in (source,output)]
    for name in ("en","hi","safe_hi","safe_english"):
        x=np.fromfile(root/f".local-build/speech/{name}.pcm",dtype="<f4",count=64600).reshape(1,-1)
        a,b=[s.run(None,{"wav":x})[0] for s in sessions]
        print(name,float(np.max(abs(a-b))))
        np.testing.assert_allclose(a,b,atol=1e-4,rtol=1e-4)
