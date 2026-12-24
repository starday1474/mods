"""Export the greatbow item models for viewers and editors.

Usage: python3 tools/greatbows/export.py OUT.zip
Writes Blockbench/<bow>.bbmodel (java_block) and GLB/<bow>.glb for all 13 bows.
"""
import base64, json, struct, sys, uuid, zipfile
from pathlib import Path
import numpy as np
sys.path.insert(0, str(Path(__file__).resolve().parents[2]))
from tools.greatbows.pose import ASSETS, bow_faces  # noqa: E402

LANG = json.loads((ASSETS / "lang/ko_kr.json").read_text())


def bbmodel(bow, png):
    model = json.loads((ASSETS / f"models/item/{bow}.json").read_text())
    uid = lambda s: str(uuid.uuid5(uuid.NAMESPACE_URL, f"goddessrpg/{bow}/{s}"))
    size = struct.unpack(">II", png[16:24]); elements = []
    for i, e in enumerate(model["elements"]):
        r = e.get("rotation"); rot = [0, 0, 0]
        if r: rot["xyz".index(r["axis"])] = r["angle"]
        elements.append({"name": f"box {i}", "type": "cube", "from": e["from"], "to": e["to"], "origin": r["origin"] if r else [8, 8, 8],
                         "rotation": rot, "uuid": uid(i),
                         "faces": {k: {"texture": 0, "uv": [f["uv"][n] * size[n % 2] / 16 for n in range(4)]} for k, f in e["faces"].items()}})
    return {"meta": {"format_version": "4.10", "model_format": "java_block", "box_uv": False}, "name": LANG[f"item.goddessrpg.{bow}"],
            "resolution": {"width": size[0], "height": size[1]}, "elements": elements, "outliner": [e["uuid"] for e in elements],
            "display": model["display"],
            "textures": [{"uuid": uid("texture"), "id": "0", "name": f"{bow}.png", "source": "data:image/png;base64," + base64.b64encode(png).decode()}]}


def glb(bow, png):
    quads, uvs, _, _ = bow_faces(bow); quads = quads - .5
    uv = np.array([[(u[0], u[1]), (u[2], u[1]), (u[2], u[3]), (u[0], u[3])] for u in uvs]) / 16
    n = np.cross(quads[:, 1] - quads[:, 0], quads[:, 3] - quads[:, 0]); n /= np.linalg.norm(n, axis=1, keepdims=True)
    # Corners start at the texture's top left and run clockwise as seen from outside, glTF wants counter-clockwise.
    order = [0, 3, 2, 0, 2, 1]
    parts = [a.astype("<f4") for a in (quads[:, order].reshape(-1, 3), np.repeat(-n, 6, axis=0), uv[:, order].reshape(-1, 2))]
    blob, views = b"", []
    for data, target in [(p.tobytes(), 34962) for p in parts] + [(png, None)]:
        views.append({"buffer": 0, "byteOffset": len(blob), "byteLength": len(data), **({"target": target} if target else {})})
        blob += data + b"\0" * (-len(data) % 4)
    head = {"asset": {"version": "2.0"}, "scene": 0, "scenes": [{"nodes": [0]}], "nodes": [{"mesh": 0, "name": LANG[f"item.goddessrpg.{bow}"]}],
            "meshes": [{"primitives": [{"attributes": {"POSITION": 0, "NORMAL": 1, "TEXCOORD_0": 2}, "material": 0}]}],
            "buffers": [{"byteLength": len(blob)}], "bufferViews": views,
            "accessors": [{"bufferView": i, "componentType": 5126, "count": len(p), "type": t, **({"min": p.min(0).tolist(), "max": p.max(0).tolist()} if i == 0 else {})}
                          for i, (p, t) in enumerate(zip(parts, ("VEC3", "VEC3", "VEC2")))],
            "images": [{"bufferView": 3, "mimeType": "image/png"}], "samplers": [{"magFilter": 9728, "minFilter": 9728}], "textures": [{"source": 0, "sampler": 0}],
            "materials": [{"pbrMetallicRoughness": {"baseColorTexture": {"index": 0}, "metallicFactor": 0, "roughnessFactor": 1}, "alphaMode": "MASK"}]}
    text = json.dumps(head, ensure_ascii=False).encode(); text += b" " * (-len(text) % 4)
    body = struct.pack("<I4s", len(text), b"JSON") + text + struct.pack("<I4s", len(blob), b"BIN\0") + blob
    return b"glTF" + struct.pack("<II", 2, 12 + len(body)) + body


def main():
    with zipfile.ZipFile(sys.argv[1], "w", zipfile.ZIP_DEFLATED) as z:
        for f in sorted((ASSETS / "models/item").glob("*_bow.json")):
            png = (ASSETS / f"textures/item/{f.stem}.png").read_bytes()
            z.writestr(f"Blockbench/{f.stem}.bbmodel", json.dumps(bbmodel(f.stem, png), ensure_ascii=False)); z.writestr(f"GLB/{f.stem}.glb", glb(f.stem, png))


if __name__ == "__main__":
    main()
