"""Generate Desire Paths recipes, tags, and grass blockstates from a TFC jar.

The script reads TerraFirmaCraft's own blockstates so a new soil or rock is picked up
on the next build. Output is written into src/main/resources.
"""

from __future__ import annotations

import json
import shutil
import struct
import sys
import zipfile
import zlib
from pathlib import Path

VARIANTS = (
    "grass",
    "clay_grass",
    "duff",
    "clay_duff",
)
SINGLES = ("peat_grass", "kaolin_clay_grass")
SOIL_RESULT = {
    "grass": "dirt",
    "clay_grass": "clay",
    "duff": "dirt",
    "clay_duff": "clay",
    "peat_grass": "peat",
    "kaolin_clay_grass": "red_kaolin_clay",
}
# Small land animals from 1.3. Fish and aquatic critters come from #tfc:water_ambient.
LAND_CRITTERS = (
    "penguin",
    "frog",
    "chicken",
    "duck",
    "quail",
    "rabbit",
    "fox",
    "grouse",
    "pheasant",
    "turkey",
    "peafowl",
    "rat",
    "cat",
    "dog",
)
# TFC 4 puts crops on the vanilla tag and berry bushes on spreading_bushes.
TAG_BLACKLIST = (
    ("minecraft:crops", "data/minecraft/tags/block/crops.json"),
    ("tfc:fruit_tree_branches", "data/tfc/tags/block/fruit_tree_branches.json"),
    ("tfc:fruit_tree_leaves", "data/tfc/tags/block/fruit_tree_leaves.json"),
    ("tfc:fruit_tree_saplings", "data/tfc/tags/block/fruit_tree_saplings.json"),
    ("tfc:spreading_bushes", "data/tfc/tags/block/spreading_bushes.json"),
)
TEXTURE_SOURCE = Path(r"C:\Users\greenwich\AppData\Local\Temp\tfcdesirepaths\extracted\assets\tfcdesirepaths\textures\block")


def main() -> None:
    if len(sys.argv) != 3:
        print("usage: generate_resources.py <tfc.jar> <resources-dir>", file=sys.stderr)
        sys.exit(2)
    jar_path = Path(sys.argv[1])
    resources = Path(sys.argv[2])
    with zipfile.ZipFile(jar_path) as jar:
        names = set(jar.namelist())
        generate(jar, names, resources)
    copy_textures(resources)
    write_duff_overlays(jar_path, resources)
    print("generated desire paths resources")


def generate(jar: zipfile.ZipFile, names: set[str], resources: Path) -> None:
    clear(resources / "data" / "tfcdesirepaths")
    clear(resources / "assets" / "tfc" / "blockstates")
    clear(resources / "assets" / "tfcdesirepaths" / "models")

    write_json(
        resources / "assets" / "tfcdesirepaths" / "models" / "block" / "grass_top.json",
        grass_top_model(),
    )
    write_json(
        resources / "assets" / "tfcdesirepaths" / "models" / "block" / "duff_top.json",
        duff_top_model(),
    )

    soils = discover_soils(names)
    for block_id, state_path in soils:
        write_degraded_blockstate(jar, resources, block_id, state_path)
        write_soil_recipe(resources, names, block_id)

    write_mud_and_gravel(resources, names)
    rocks = discover_rocks(names)
    write_rock_recipes(resources, rocks)
    write_rock_tag(resources, rocks)
    write_snow(resources, names)
    write_block_tags(resources, names)
    write_entity_tags(resources, names, jar)


def discover_soils(names: set[str]) -> list[tuple[str, str]]:
    found: list[tuple[str, str]] = []
    for family in VARIANTS:
        prefix = f"assets/tfc/blockstates/{family}/"
        for name in sorted(names):
            if name.startswith(prefix) and name.endswith(".json"):
                variant = name[len(prefix) : -len(".json")]
                found.append((f"tfc:{family}/{variant}", name))
    for single in SINGLES:
        path = f"assets/tfc/blockstates/{single}.json"
        if path in names:
            found.append((f"tfc:{single}", path))
    if not found:
        raise SystemExit("TFC jar has no connected grass blockstates")
    return found


def write_degraded_blockstate(jar: zipfile.ZipFile, resources: Path, block_id: str, state_path: str) -> None:
    state = json.loads(jar.read(state_path))
    texture = top_texture(jar, state)
    model_prefix = block_id.split(":", 1)[1]
    family = model_prefix.split("/", 1)[0]
    duff = family in ("duff", "clay_duff")
    parent = "tfcdesirepaths:block/duff_top" if duff else "tfcdesirepaths:block/grass_top"
    overlay_name = "duff" if duff else "grass"
    for level in range(1, 6):
        overlay = f"tfcdesirepaths:block/{overlay_name}_{level}"
        write_json(
            resources / "assets" / "tfcdesirepaths" / "models" / "block" / model_prefix / f"top_{level}.json",
            {
                "parent": parent,
                "textures": {
                    "texture": texture,
                    "overlay": overlay,
                    "particle": overlay,
                },
            },
        )
    multipart = []
    for part in state.get("multipart", []):
        if snowy_false(part) and uses_plain_top(part):
            for level in range(6):
                copy = json.loads(json.dumps(part))
                copy.setdefault("when", {})["degradation"] = level
                if level > 0:
                    replace_top_models(copy, level)
                multipart.append(copy)
        else:
            multipart.append(part)
    relative = state_path[len("assets/tfc/blockstates/") :]
    write_json(resources / "assets" / "tfc" / "blockstates" / relative, {"multipart": multipart})


def top_texture(jar: zipfile.ZipFile, state: dict) -> str:
    for part in state.get("multipart", []):
        for model in iter_models(part.get("apply")):
            path = str(model.get("model", ""))
            if is_plain_top(path):
                namespace, model_id = path.split(":", 1)
                model_path = f"assets/{namespace}/models/{model_id}.json"
                data = json.loads(jar.read(model_path))
                texture = data.get("textures", {}).get("texture")
                if not texture:
                    raise SystemExit(f"{model_path} has no texture")
                return texture
    raise SystemExit("connected grass blockstate has no top model")


def snowy_false(part: dict) -> bool:
    when = part.get("when")
    return isinstance(when, dict) and when.get("snowy") is False


def uses_plain_top(part: dict) -> bool:
    return any(is_plain_top(str(model.get("model", ""))) for model in iter_models(part.get("apply")))


def is_plain_top(model: str) -> bool:
    return model.endswith("/top")


def iter_models(apply):
    if isinstance(apply, list):
        for item in apply:
            if isinstance(item, dict):
                yield item
    elif isinstance(apply, dict) and "model" in apply:
        yield apply


def replace_top_models(part: dict, level: int) -> None:
    apply = part.get("apply")
    models = apply if isinstance(apply, list) else [apply]
    for model in models:
        path = str(model.get("model", ""))
        if is_plain_top(path):
            model["model"] = "tfcdesirepaths:" + path.split(":", 1)[1] + f"_{level}"


def write_soil_recipe(resources: Path, names: set[str], block_id: str) -> None:
    result = soil_result(block_id)
    if not block_exists(names, result):
        print(f"skip recipe {block_id}: missing result {result}")
        return
    family, _, variant = block_id.split(":", 1)[1].partition("/")
    if variant:
        path = resources / "data" / "tfcdesirepaths" / "recipe" / "compact" / family / f"{variant}.json"
    else:
        path = resources / "data" / "tfcdesirepaths" / "recipe" / "compact" / f"{family}.json"
    write_json(path, recipe(block_id, result, chance=150, chance_factor=20))


def soil_result(block_id: str) -> str:
    path = block_id.split(":", 1)[1]
    if "/" in path:
        family, variant = path.split("/", 1)
        return f"tfc:{SOIL_RESULT[family]}/{variant}"
    return f"tfc:{SOIL_RESULT[path]}"


def write_mud_and_gravel(resources: Path, names: set[str]) -> None:
    gravel_inputs = {"dirt": [], "coarse_dirt": []}
    for family in gravel_inputs:
        prefix = f"assets/tfc/blockstates/{family}/"
        for name in sorted(names):
            if not (name.startswith(prefix) and name.endswith(".json")):
                continue
            variant = name[len(prefix) : -len(".json")]
            dirt = f"tfc:{family}/{variant}"
            gravel_inputs[family].append(dirt)
            mud = f"tfc:mud/{variant}"
            if block_exists(names, mud):
                write_json(
                    resources / "data" / "tfcdesirepaths" / "recipe" / "compact" / "mud" / family / f"{variant}.json",
                    recipe(dirt, mud, chance=150, mud=True),
                )
    # #tfc:dirt in 4.2 also contains duff and rooted dirt. Those blocks have no gravel recipe.
    # Fallback result is only used when the chunk has no rock data.
    if block_exists(names, "tfc:rock/gravel/granite"):
        for family, blocks in gravel_inputs.items():
            if not blocks:
                continue
            write_json(
                resources / "data" / "tfcdesirepaths" / "recipe" / "compact" / "gravel" / f"{family}.json",
                recipe_blocks(blocks, "tfc:rock/gravel/granite", chance=600, chance_factor=400, use_local_rock=True),
            )


def discover_rocks(names: set[str]) -> list[str]:
    prefix = "assets/tfc/blockstates/rock/raw/"
    rocks = []
    for name in sorted(names):
        if name.startswith(prefix) and name.endswith(".json"):
            rock = name[len(prefix) : -len(".json")]
            needed = [
                f"assets/tfc/blockstates/rock/gravel/{rock}.json",
                f"assets/tfc/blockstates/rock/cobble/{rock}.json",
                f"assets/tfc/blockstates/rock/hardened/{rock}.json",
            ]
            if all(path in names for path in needed):
                rocks.append(rock)
    return rocks


def write_rock_recipes(resources: Path, rocks: list[str]) -> None:
    steps = (
        ("gravel", "cobble", 1000, 400),
        ("cobble", "raw", 1200, 800),
        ("raw", "hardened", 1500, 800),
    )
    for source, result, chance, factor in steps:
        for rock in rocks:
            write_json(
                resources / "data" / "tfcdesirepaths" / "recipe" / "compact" / result / f"{rock}.json",
                recipe(
                    f"tfc:rock/{source}/{rock}",
                    f"tfc:rock/{result}/{rock}",
                    chance=chance,
                    chance_factor=factor,
                    rock=True,
                ),
            )


def write_rock_tag(resources: Path, rocks: list[str]) -> None:
    values = []
    for kind in ("gravel", "cobble", "raw"):
        values.extend(f"tfc:rock/{kind}/{rock}" for rock in rocks)
    write_json(
        resources / "data" / "tfcdesirepaths" / "tags" / "block" / "rock_wear.json",
        {"replace": False, "values": values},
    )


def write_snow(resources: Path, names: set[str]) -> None:
    if "assets/tfc/blockstates/snow_pile.json" not in names:
        print("skip snow: tfc:snow_pile is absent")
        return
    body = recipe("minecraft:snow", "minecraft:air", chance=60, chance_factor=5, snow=True)
    pile = recipe("tfc:snow_pile", "minecraft:air", chance=60, chance_factor=5, snow=True)
    write_json(resources / "data" / "tfcdesirepaths" / "recipe" / "compact" / "snow_layer.json", body)
    write_json(resources / "data" / "tfcdesirepaths" / "recipe" / "compact" / "snow_pile.json", pile)


def write_block_tags(resources: Path, names: set[str]) -> None:
    values: list[str] = []
    for tag, path in TAG_BLACKLIST:
        if path in names:
            values.append(f"#{tag}")
        else:
            print(f"skip blacklist tag {tag}: not in the TFC jar")
    prefix = "assets/tfc/blockstates/wild_crop/"
    for name in sorted(names):
        if name.startswith(prefix) and name.endswith(".json"):
            values.append("tfc:wild_crop/" + name[len(prefix) : -len(".json")])
    plant = "assets/tfc/blockstates/plant/"
    for name in sorted(names):
        if name.startswith(plant) and name.endswith(".json") and "berry" in name:
            values.append("tfc:plant/" + name[len(plant) : -len(".json")])
    write_json(
        resources / "data" / "tfcdesirepaths" / "tags" / "block" / "trample_blacklist.json",
        {"replace": False, "values": values},
    )
    write_json(
        resources / "data" / "tfcdesirepaths" / "tags" / "block" / "trample_whitelist.json",
        {"replace": False, "values": []},
    )


def write_entity_tags(resources: Path, names: set[str], jar: zipfile.ZipFile) -> None:
    lang_path = "assets/tfc/lang/en_us.json"
    lang = json.loads(jar.read(lang_path)) if lang_path in names else {}
    values: list[object] = ["minecraft:bee", {"id": "firmalife:bee", "required": False}]
    if "data/tfc/tags/entity_type/water_ambient.json" in names:
        values.append("#tfc:water_ambient")
    else:
        print("skip #tfc:water_ambient: tag missing")
    for name in LAND_CRITTERS:
        if f"entity.tfc.{name}" in lang:
            values.append(f"tfc:{name}")
        else:
            print(f"skip entity tfc:{name}: not in TFC lang")
    write_json(
        resources / "data" / "tfcdesirepaths" / "tags" / "entity_type" / "entity_blacklist.json",
        {"replace": False, "values": values},
    )
    write_json(
        resources / "data" / "tfcdesirepaths" / "tags" / "entity_type" / "trampling_entities.json",
        {"replace": False, "values": []},
    )


def recipe(ingredient: str, result: str, chance: int, chance_factor: int = 0, mud: bool = False, use_local_rock: bool = False, rock: bool = False, snow: bool = False) -> dict:
    body = {
        "type": "tfcdesirepaths:compact",
        "ingredient": [ingredient],
        "result": result,
        "chance": chance,
    }
    return finish(body, chance_factor, mud, use_local_rock, rock, snow)


def recipe_blocks(ingredients: list[str], result: str, chance: int, chance_factor: int = 0, mud: bool = False, use_local_rock: bool = False, rock: bool = False, snow: bool = False) -> dict:
    body = {
        "type": "tfcdesirepaths:compact",
        "ingredient": ingredients,
        "result": result,
        "chance": chance,
    }
    return finish(body, chance_factor, mud, use_local_rock, rock, snow)


def finish(body: dict, chance_factor: int, mud: bool, use_local_rock: bool, rock: bool, snow: bool) -> dict:
    if chance_factor:
        body["chance_factor"] = chance_factor
    if mud:
        body["mud"] = True
    if use_local_rock:
        body["use_local_rock"] = True
    if rock:
        body["rock"] = True
    if snow:
        body["is_snow"] = True
    return body


def block_exists(names: set[str], block_id: str) -> bool:
    path = block_id.split(":", 1)[1]
    return f"assets/tfc/blockstates/{path}.json" in names or block_id.startswith("minecraft:")


def grass_top_model() -> dict:
    return overlay_model(tint=True)


def duff_top_model() -> dict:
    return overlay_model(tint=False)


def overlay_model(tint: bool) -> dict:
    overlay_face = {"uv": [0, 0, 16, 16], "texture": "#overlay", "cullface": "north"}
    if tint:
        overlay_face["tintindex"] = 1
    return {
        "parent": "block/block",
        "elements": [
            {
                "from": [0, 0, 0],
                "to": [16, 16, 0],
                "faces": {"north": {"uv": [0, 0, 16, 16], "texture": "#texture", "cullface": "north"}},
            },
            {
                "from": [0, 0, 0],
                "to": [16, 16, 0],
                "faces": {"north": overlay_face},
            },
        ],
    }


def copy_textures(resources: Path) -> None:
    target = resources / "assets" / "tfcdesirepaths" / "textures" / "block"
    target.mkdir(parents=True, exist_ok=True)
    for level in range(1, 6):
        source = TEXTURE_SOURCE / f"grass_{level}.png"
        destination = target / f"grass_{level}.png"
        if source.is_file():
            shutil.copyfile(source, destination)
        elif not destination.is_file():
            raise SystemExit(f"missing overlay texture {source}")


def write_duff_overlays(jar_path: Path, resources: Path) -> None:
    """Paint the grass wear masks with TFC duff colors. Duff has no grass tint."""
    target = resources / "assets" / "tfcdesirepaths" / "textures" / "block"
    with zipfile.ZipFile(jar_path) as jar:
        duff = read_png_rgba(jar.read("assets/tfc/textures/block/duff_top.png"))
    if len(duff) != 16 or len(duff[0]) != 16:
        raise SystemExit("TFC duff_top.png is not 16x16")
    for level in range(1, 6):
        mask = read_png_rgba((target / f"grass_{level}.png").read_bytes())
        overlay = []
        for y in range(16):
            row = []
            for x in range(16):
                if mask[y][x][3] > 0:
                    red, green, blue, _alpha = duff[y][x]
                    row.append((red, green, blue, 255))
                else:
                    row.append((0, 0, 0, 0))
            overlay.append(row)
        (target / f"duff_{level}.png").write_bytes(write_png_rgba(overlay))


def read_png_rgba(data: bytes) -> list[list[tuple[int, int, int, int]]]:
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise SystemExit("not a PNG")
    pos = 8
    width = height = bit_depth = color_type = None
    palette = b""
    transparency = b""
    compressed = b""
    while pos < len(data):
        length = struct.unpack(">I", data[pos : pos + 4])[0]
        kind = data[pos + 4 : pos + 8]
        chunk = data[pos + 8 : pos + 8 + length]
        pos += 12 + length
        if kind == b"IHDR":
            width, height, bit_depth, color_type, _comp, _filt, interlace = struct.unpack(">IIBBBBB", chunk)
            if interlace != 0:
                raise SystemExit("interlaced PNG is not supported")
        elif kind == b"PLTE":
            palette = chunk
        elif kind == b"tRNS":
            transparency = chunk
        elif kind == b"IDAT":
            compressed += chunk
        elif kind == b"IEND":
            break
    raw = zlib.decompress(compressed)
    if color_type == 6 and bit_depth == 8:
        rows = unfilter(raw, width, height, 4)
        return [[tuple(row[x * 4 : x * 4 + 4]) for x in range(width)] for row in rows]
    if color_type == 2 and bit_depth == 8:
        rows = unfilter(raw, width, height, 3)
        return [[(row[x * 3], row[x * 3 + 1], row[x * 3 + 2], 255) for x in range(width)] for row in rows]
    if color_type == 3 and bit_depth == 4:
        rows = unfilter(raw, width, height, 1, packed_bits=4)
        pixels = []
        for row in rows:
            line = []
            for x in range(width):
                packed = row[x // 2]
                index = packed >> 4 if x % 2 == 0 else packed & 0x0F
                red, green, blue = palette[index * 3 : index * 3 + 3]
                alpha = transparency[index] if index < len(transparency) else 255
                line.append((red, green, blue, alpha))
            pixels.append(line)
        return pixels
    raise SystemExit(f"unsupported PNG format depth={bit_depth} color={color_type}")


def unfilter(raw: bytes, width: int, height: int, bpp: int, packed_bits: int = 8) -> list[bytes]:
    stride = (width * packed_bits + 7) // 8 if packed_bits < 8 else width * bpp
    filter_bpp = 1 if packed_bits < 8 else bpp
    rows = []
    offset = 0
    previous = bytes(stride)
    for _y in range(height):
        filter_type = raw[offset]
        offset += 1
        row = bytearray(raw[offset : offset + stride])
        offset += stride
        if filter_type == 1:
            for x in range(stride):
                left = row[x - filter_bpp] if x >= filter_bpp else 0
                row[x] = (row[x] + left) & 255
        elif filter_type == 2:
            for x in range(stride):
                row[x] = (row[x] + previous[x]) & 255
        elif filter_type == 3:
            for x in range(stride):
                left = row[x - filter_bpp] if x >= filter_bpp else 0
                row[x] = (row[x] + ((left + previous[x]) // 2)) & 255
        elif filter_type == 4:
            for x in range(stride):
                left = row[x - filter_bpp] if x >= filter_bpp else 0
                up = previous[x]
                up_left = previous[x - filter_bpp] if x >= filter_bpp else 0
                row[x] = (row[x] + paeth(left, up, up_left)) & 255
        elif filter_type != 0:
            raise SystemExit(f"unsupported PNG filter {filter_type}")
        previous = bytes(row)
        rows.append(previous)
    return rows


def paeth(left: int, up: int, up_left: int) -> int:
    estimate = left + up - up_left
    dist_left = abs(estimate - left)
    dist_up = abs(estimate - up)
    dist_up_left = abs(estimate - up_left)
    if dist_left <= dist_up and dist_left <= dist_up_left:
        return left
    if dist_up <= dist_up_left:
        return up
    return up_left


def write_png_rgba(pixels: list[list[tuple[int, int, int, int]]]) -> bytes:
    height = len(pixels)
    width = len(pixels[0])
    raw = bytearray()
    for row in pixels:
        raw.append(0)
        for red, green, blue, alpha in row:
            raw.extend((red, green, blue, alpha))

    def chunk(kind: bytes, body: bytes) -> bytes:
        return struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body) & 0xFFFFFFFF)

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", zlib.compress(bytes(raw), 9)) + chunk(b"IEND", b"")


def clear(path: Path) -> None:
    if path.exists():
        shutil.rmtree(path)


def write_json(path: Path, body: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(body, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
