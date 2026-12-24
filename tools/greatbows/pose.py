"""Draw the archer holding a real greatbow model during a motion, and measure the bow's clearance.

Usage: python3 tools/greatbows/pose.py BOW CLIP OUT.png [--gif] [--times 0,0.4,0.8]
Coordinates are Minecraft-like blocks: y up, the archer looks toward -z.
"""
from __future__ import annotations
import argparse, json, sys
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw
sys.path.insert(0, str(Path(__file__).resolve().parents[2]))
from tools.anim import build_anims, efanim, preview  # noqa: E402

REPO = Path(__file__).resolve().parents[2]
ASSETS = REPO / "mod/src/main/resources/assets/goddessrpg"
CLIPS = ASSETS / "animmodels/animations/biped/combat"
JAR = REPO / ".cache/jars/epic-fight-21.17.3.1-mc1.21.1-neoforge.jar"
CORNERS = {"north": "110 010 000 100", "south": "011 111 101 001", "west": "010 011 001 000",
           "east": "111 110 100 101", "up": "010 110 111 011", "down": "001 101 100 000"}


def rot(axis, deg):
    a = np.radians(deg); c, s = np.cos(a), np.sin(a); m = np.eye(4)
    i, j = {"x": (1, 2), "y": (2, 0), "z": (0, 1)}[axis]
    m[i, i] = m[j, j] = c; m[i, j] = -s; m[j, i] = s
    return m


def move(v):
    m = np.eye(4); m[:3, 3] = v
    return m


def scale(v):
    return np.diag([*v, 1.0])


B2M = rot("x", -90)


def bow_faces(bow):
    """(faces N x 4 x 3 in blocks, uv boxes, texture)."""
    model = json.loads((ASSETS / f"models/item/{bow}.json").read_text())
    tex = np.array(Image.open(ASSETS / f"textures/item/{bow}.png").convert("RGBA"))
    quads, uvs = [], []
    for e in model["elements"]:
        lo, hi, r = np.array(e["from"], float), np.array(e["to"], float), e.get("rotation")
        for name, face in e["faces"].items():
            p = np.array([[(hi if k == "1" else lo)[i] for i, k in enumerate(c)] for c in CORNERS[name].split()])
            if r:
                p = (p - r["origin"]) @ rot(r["axis"], r["angle"])[:3, :3].T + r["origin"]
            quads.append(p / 16); uvs.append(face["uv"])
    return np.array(quads), uvs, tex, model["display"]["thirdperson_lefthand"]


def bow_matrix(bow, world, disp, hand="offhand", joint="Tool_L"):
    skin = json.loads((ASSETS / f"item_skins/{bow}.json").read_text())["transforms"][hand][joint]
    rx, ry, rz = skin["rotation"]
    c = move(skin["translation"]) @ rot("z", rz) @ rot("y", ry) @ rot("x", rx) @ scale(skin["scale"])
    t = move(np.array(disp["translation"]) / 16) @ rot("y", 90) @ scale(disp["scale"]) @ move([-.5] * 3)
    return B2M @ world[joint] @ c @ t


def world_at(arm, anim, t):
    return efanim.world_matrices(arm, preview.sample(anim, t, arm))


def apply(m, p):
    return p @ m[:3, :3].T + m[:3, 3]


def draw(tris, quads, uvs, tex, yaw, size=(460, 460), px=130, centre=(0, 1.15, 0)):
    view = (rot("x", 12) @ rot("y", yaw))[:3, :3]
    w, h = size; img = np.zeros((h, w, 3), np.uint8); img[:] = (74, 80, 92); depth = np.full((h, w), -1e9)
    light = np.array([.35, .75, .55])

    def fill(p, colour, uv=None):
        q = (p - centre) @ view.T; s = q[:, :2] * [px, -px] + [w / 2, h / 2]
        n = np.cross(p[1] - p[0], p[-1] - p[0]); ln = np.linalg.norm(n)
        if ln < 1e-9: return
        shade = .6 + .4 * abs(n / ln @ light)
        e1, e2 = s[1] - s[0], s[-1] - s[0]; d = e1[0] * e2[1] - e1[1] * e2[0]
        if abs(d) < 1e-6: return
        x0, y0 = np.maximum(np.floor(s.min(0)).astype(int), 0); x1, y1 = np.minimum(np.ceil(s.max(0)).astype(int), [w - 1, h - 1])
        if x1 < x0 or y1 < y0: return
        gx, gy = np.meshgrid(np.arange(x0, x1 + 1) + .5 - s[0][0], np.arange(y0, y1 + 1) + .5 - s[0][1])
        a, b = (gx * e2[1] - gy * e2[0]) / d, (e1[0] * gy - e1[1] * gx) / d
        z = q[0][2] + a * (q[1][2] - q[0][2]) + b * (q[-1][2] - q[0][2])
        m = (a >= 0) & (b >= 0) & ((a <= 1) & (b <= 1) if uv is not None else a + b <= 1)
        win = depth[y0:y1 + 1, x0:x1 + 1]; m &= z > win
        if uv is not None:
            th, tw = tex.shape[:2]
            u = np.clip(((uv[0] + (uv[2] - uv[0]) * a) / 16 * tw).astype(int), 0, tw - 1)
            v = np.clip(((uv[1] + (uv[3] - uv[1]) * b) / 16 * th).astype(int), 0, th - 1)
            c = tex[v, u]; m &= c[..., 3] > 40; col = c[..., :3][m]
        else:
            col = np.array(colour)
        win[m] = z[m]; img[y0:y1 + 1, x0:x1 + 1][m] = (col * shade).astype(np.uint8)

    for k in range(-3, 4):  # ground grid
        for a, b in (((k, 0, -3), (k, 0, 3)), ((-3, 0, k), (3, 0, k))):
            a, b = np.array(a, float), np.array(b, float); o = np.array([.012, 0, 0]) if a[0] == b[0] else np.array([0, 0, .012])
            fill(np.array([a - o, b - o, b + o, a + o])[[0, 1, 3]], (120, 126, 138)); fill(np.array([b + o, a + o, b - o]), (120, 126, 138))
    for p, c in tris: fill(p, c)
    for p, uv in zip(quads, uvs): fill(p, None, uv)
    return Image.fromarray(img)


def frames(bow, clip, times, yaw=(-60, 35)):
    arm = build_anims.load_ef_armature(JAR); mesh = json.loads(preview._read("jar:" + preview.ARM_ENTRY)); faces = preview._faces(mesh)
    anim = efanim.load_animation(CLIPS / f"{clip}.json"); quads, uvs, tex, disp = bow_faces(bow); out = []
    colours = {k: tuple(int(v[i:i + 2], 16) for i in (1, 3, 5)) for k, v in preview.PART_COLORS.items()}
    root = [apply(B2M, world_at(arm, anim, t)["Root"][:3, 3]) for t in times]
    centre = (np.min(root, 0) + np.max(root, 0)) / 2; centre[1] = 1.15; px = 130 - 16 * np.ptp(root, 0).max()
    for t in times:
        world = world_at(arm, anim, t); body = apply(B2M, preview.skin(arm, mesh, world)); q = apply(bow_matrix(bow, world, disp), quads.reshape(-1, 3)).reshape(-1, 4, 3)
        tris = [(body[list(f)], colours.get(n, (150, 150, 150))) for n, f in faces]
        parts = [draw(tris, q, uvs, tex, y, px=px, centre=centre) for y in yaw]
        im = Image.new("RGB", (sum(p.width for p in parts), parts[0].height)); x = 0
        for p in parts: im.paste(p, (x, 0)); x += p.width
        ImageDraw.Draw(im).text((8, 6), f"{bow}  {clip}  {t:.2f}s", fill=(255, 240, 200)); out.append(im)
    return out


def main():
    a = argparse.ArgumentParser(); a.add_argument("bow"); a.add_argument("clip"); a.add_argument("out"); a.add_argument("--gif", action="store_true"); a.add_argument("--times"); a = a.parse_args()
    length = max(tr.times[-1] for tr in efanim.load_animation(CLIPS / f"{a.clip}.json").tracks.values())
    times = [float(x) for x in a.times.split(",")] if a.times else np.arange(0, length + 1e-6, .05) if a.gif else np.linspace(0, length, 6)
    fr = frames(a.bow, a.clip, times)
    if a.gif: fr[0].save(a.out, save_all=True, append_images=fr[1:], duration=50, loop=0); return
    cols = 3; o = Image.new("RGB", (cols * fr[0].width, -(-len(fr) // cols) * fr[0].height))
    for i, f in enumerate(fr): o.paste(f, (i % cols * f.width, i // cols * f.height))
    o.save(a.out)


if __name__ == "__main__":
    main()
