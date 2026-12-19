"""Export the Quantum Cube's Blockbench projects: one block model per member of each size, and the core's layers.

The projects read their texture from textures/block/quantum_cube/. Run with --output to regenerate elsewhere.
"""
import argparse
import itertools
import json
from pathlib import Path

from export_beam_former_models import NS, REPO, export_elements

EDGES = (3, 4, 5)
# Top-level groups of the core project: the centre stays still, the outer and inner layers turn opposite ways.
CORE_LAYERS = ("centre", "outer", "inner")


def core_layers(project):
    """The element ids under each top-level group of the core project, by group name."""
    names = {group["uuid"]: group["name"] for group in project.get("groups", [])}

    def ids(node):
        if isinstance(node, str):
            return {node}
        return set().union(*(ids(child) for child in node["children"])) if node["children"] else set()

    layers = {}
    for node in project["outliner"]:
        if isinstance(node, str):
            raise ValueError("every core element must sit in a centre, outer or inner group")
        name = node.get("name") or names.get(node["uuid"])
        if name not in CORE_LAYERS:
            raise ValueError(f"unknown core group {name}; use {', '.join(CORE_LAYERS)}")
        if name in layers:
            raise ValueError(f"core group {name} appears twice; each layer is one group")
        layers[name] = ids(node)
    missing = [layer for layer in CORE_LAYERS if not layers.get(layer)]
    if missing:
        raise ValueError(f"core groups {', '.join(missing)} are missing or empty")
    return layers


def export(projects, output):
    assets = output / "assets" / NS
    models = assets / "models/block"
    models.mkdir(parents=True, exist_ok=True)

    def model(name, source, elements):
        names = {str(i): f"{NS}:block/quantum_cube/{Path(t['name']).stem}" for i, t in enumerate(source["textures"])}
        names["particle"] = f"{NS}:block/quantum_cube/quantum"
        (models / f"{name}.json").write_text(json.dumps(
            {"parent": "minecraft:block/block", "render_type": "cutout", "textures": names, "elements": elements},
            indent=2) + "\n")

    def check(name, elements):
        for element in elements:
            if not all(-16 <= c <= 32 for c in element["from"] + element["to"]):
                raise ValueError(f"{element['name']} reaches past -16..32 in {name}")
            rotation = element.get("rotation")
            if rotation and rotation["angle"] not in (-45, -22.5, 22.5, 45):
                raise ValueError(f"{element['name']} turns {rotation['angle']}; use -45, -22.5, 22.5 or 45")

    count = 0
    for edge in EDGES:
        project = json.loads((projects / f"quantum_cube_{edge}.bbmodel").read_text())
        for element in project["elements"]:
            if sum(1 for r in element.get("rotation") or [0, 0, 0] if r) > 1:
                raise ValueError(f"{element['name']} turns about more than one axis")
            if not all(0 <= c <= 16 * edge for c in element["from"] + element["to"]):
                raise ValueError(f"{element['name']} reaches outside 0..{16 * edge} in quantum_cube_{edge}")
        # Member (x, y, z) is the block at that offset from the body's lowest corner.
        for x, y, z in itertools.product(range(edge), repeat=3):
            lo = (16 * x, 16 * y, 16 * z)
            name = f"quantum_cube_{edge}_{x}{y}{z}"
            elements = export_elements(project, (lo, tuple(c + 16 for c in lo)), lo)
            check(name, elements)
            model(name, project, elements)
            count += 1
    core = json.loads((projects / "quantum_cube_core.bbmodel").read_text())
    layers = core_layers(core)
    for layer in CORE_LAYERS:
        part = {**core, "elements": [e for e in core["elements"] if e["uuid"] in layers.get(layer, set())]}
        elements = export_elements(part)
        check(f"quantum_cube_core_{layer}", elements)
        model(f"quantum_cube_core_{layer}", core, elements)
        count += 1
    print(f"Exported {count} Quantum Cube models.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--projects", type=Path, default=REPO / "tools/blockbench/projects")
    parser.add_argument("--output", type=Path, default=REPO / "common/src/main/resources")
    args = parser.parse_args()
    export(args.projects, args.output)
