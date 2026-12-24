"""Geometric clearance and composite-layer checks for all greatbow (archer_*) motions."""
from __future__ import annotations

import json
from pathlib import Path

import numpy as np
import pytest

from tools.anim import build_anims, efanim, preview
from tools.greatbows import build as build_bows
from tools.greatbows import pose

REPO = Path(__file__).resolve().parents[3]
ANIM_SRC = REPO / "mod/anim"
ANIM_OUT = REPO / "mod/src/main/resources/assets/goddessrpg/animmodels/animations/biped/combat"
ITEM_SKINS = REPO / "mod/src/main/resources/assets/goddessrpg/item_skins"
JAR = REPO / ".cache/jars/epic-fight-21.17.3.1-mc1.21.1-neoforge.jar"

needs_jar = pytest.mark.skipif(not JAR.is_file(), reason="EF jar not cached")

MIDDLE_CLIPS = ("archer_carry", "archer_draw", "archer_charge_hold")
UPPER_HIGH_CLIPS = (
    "archer_draw_in",
    "archer_quick_shot",
    "archer_charge_shot",
    "archer_follow_shot",
    "archer_power_shot",
    "archer_power_finish",
    "archer_skill",
)
BASE_LAYER_CLIPS = (
    "archer_pierce_stance",
    "archer_backstep_shot",
    "archer_charge_step",
    "archer_charge_step_left",
    "archer_charge_step_forward",
    "archer_charge_step_back",
)
ALL_BOW_IDS = (
    "ash_bow", "iron_bow", "reed_bow", "ember_bow", "tide_bow", "frost_bow", "thorn_bow",
    "volt_bow", "moth_bow", "sun_bow", "reef_bow", "eclipse_bow", "aurora_bow",
)


def test_archer_layer_data_outputs():
    for name in MIDDLE_CLIPS:
        data = json.loads((ANIM_OUT / "data" / f"{name}.json").read_text())
        assert data["layer"] == "COMPOSITE_LAYER", name
        assert data["priority"] == "MIDDLE", name
        assert data["masks"] == [{"livingmotion": "ALL", "type": "root_upper_joints"}], name
    for name in UPPER_HIGH_CLIPS:
        data = json.loads((ANIM_OUT / "data" / f"{name}.json").read_text())
        assert data["layer"] == "COMPOSITE_LAYER", name
        assert data["priority"] == "HIGH", name
        assert data["masks"] == [{"livingmotion": "ALL", "type": "root_upper_joints"}], name
    for name in BASE_LAYER_CLIPS:
        assert not (ANIM_OUT / "data" / f"{name}.json").exists(), f"{name} should stay on BASE_LAYER"


def _bow_corners(bow_id: str) -> tuple[np.ndarray, dict]:
    quads, _, _, disp = pose.bow_faces(bow_id)
    return np.unique(quads.reshape(-1, 3).round(4), axis=0), disp


def _body_boxes(arm, mesh, world):
    """Torso and head as boxes in their own joint space: (joint, world -> joint, low, high)."""
    body, faces, boxes = pose.apply(pose.B2M, preview.skin(arm, mesh, world)), preview._faces(mesh), []
    for joint, names in (("Chest", ("torso", "jacket")), ("Head", ("head",))):
        inv = np.linalg.inv(pose.B2M @ world[joint])
        q = pose.apply(inv, body[np.unique([i for n, f in faces if n in names for i in f])])
        boxes.append((joint, inv, q.min(0) + .02, q.max(0) - .02))
    return boxes


def _assert_clear(points, boxes, what):
    assert points[:, 1].min() >= 0.05, f"{what} touches the ground {points[:, 1].min():.3f}"
    for joint, inv, lo, hi in boxes:
        q = pose.apply(inv, points)
        assert not ((q > lo) & (q < hi)).all(1).any(), f"{what} cuts into {joint}"


@needs_jar
def test_all_16_archer_motions_clear_body_and_ground():
    """Every corner of every real bow model, in every motion."""
    arm = build_anims.load_ef_armature(JAR)
    mesh = json.loads(preview._read("jar:" + preview.ARM_ENTRY))
    bows = {b: _bow_corners(b) for b in ALL_BOW_IDS}
    expected = sorted(MIDDLE_CLIPS + UPPER_HIGH_CLIPS + BASE_LAYER_CLIPS)
    assert sorted(p.stem for p in ANIM_SRC.glob("archer_*.json")) == expected
    for name in expected:
        length = float(json.loads((ANIM_SRC / f"{name}.json").read_text())["length"])
        anim = efanim.load_animation(ANIM_OUT / f"{name}.json")
        for t in np.linspace(0.0, length, max(2, int(round(length * 20)) + 1)):
            world = pose.world_at(arm, anim, float(t))
            boxes = _body_boxes(arm, mesh, world)
            for bow_id, (corners, disp) in bows.items():
                _assert_clear(pose.apply(pose.bow_matrix(bow_id, world, disp), corners), boxes, f"{bow_id} {name} t={t:.2f}")


def test_pierce_recoil_is_two_and_a_half_blocks():
    src = json.loads((ANIM_SRC / "archer_pierce_stance.json").read_text())
    track = [(k["t"], k["translate"]["Root"][1]) for k in src["keys"]]
    assert all(y == 0 for t, y in track if t <= src["phase"]["contact"])
    ys = [y for _, y in track]
    assert ys == sorted(ys, reverse=True) and ys[-1] == -2.5
    # The next move may start at recovery, so the slide has to be over by then.
    assert [y for t, y in track if t <= src["phase"]["recovery"]][-1] == -2.5


def test_bow_models_match_the_generator(tmp_path):
    for sub in ("models/item", "textures/item"):
        (tmp_path / sub).mkdir(parents=True)
    for make in build_bows.ALL:
        name = make.__name__ + "_bow"
        make().save(tmp_path, name, build_bows.display(build_bows.SIZE[make.__name__]))
        assert (tmp_path / f"models/item/{name}.json").read_text() == (build_bows.ASSETS / f"models/item/{name}.json").read_text()
        model = json.loads((tmp_path / f"models/item/{name}.json").read_text())
        assert {e.get("rotation", {}).get("angle", 0) for e in model["elements"]} <= {-45, -22.5, 0, 22.5, 45}
        assert all(-16 <= v <= 32 for e in model["elements"] for v in e["from"] + e["to"])
    assert sorted(m.__name__ + "_bow" for m in build_bows.ALL) == sorted(ALL_BOW_IDS)


@needs_jar
def test_mainhand_item_skins_clear_body_across_living_motions():
    arm = build_anims.load_ef_armature(JAR)
    mesh = json.loads(preview._read("jar:" + preview.ARM_ENTRY))
    for bow_id in ALL_BOW_IDS:
        skin = json.loads((ITEM_SKINS / f"{bow_id}.json").read_text())
        assert "renderer" not in skin, f"{bow_id} must use default RenderItemBase"
        corners, disp = _bow_corners(bow_id)
        for clip in ("biped/living/idle", "biped/living/walk", "biped/living/run"):
            world = efanim.world_matrices(arm, build_anims.load_base(f"epicfight:{clip}", arm, JAR))
            p = pose.apply(pose.bow_matrix(bow_id, world, disp, hand="mainhand", joint="Tool_R"), corners)
            _assert_clear(p, _body_boxes(arm, mesh, world), f"{bow_id} {clip}")
