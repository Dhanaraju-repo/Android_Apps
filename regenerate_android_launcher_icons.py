from __future__ import annotations

import csv
import shutil
from pathlib import Path

from PIL import Image, ImageDraw


REPO_ROOT = Path(__file__).resolve().parent
REGISTRY = REPO_ROOT / "public" / "assets" / "aistudio" / "reselected_app_registry_review_7291a07c.csv"
SOURCE_ROOT = REPO_ROOT / "all-apps-icons-512x512"
TENANT_ICONS_ROOT = REPO_ROOT / "app" / "tenant-icons"
MANIFEST = REPO_ROOT / "app" / "src" / "main" / "AndroidManifest.xml"
SPLASH_DRAWABLE = REPO_ROOT / "app" / "src" / "main" / "res" / "drawable" / "splash_window_bg.xml"

DENSITY_SIZES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}
FOREGROUND_SIZES = (108, 162, 216, 324, 432)
CONTENT_SCALE = 0.68


def read_registry_ids() -> list[str]:
    with REGISTRY.open("r", encoding="utf-8-sig", newline="") as registry_file:
        rows = csv.DictReader(registry_file)
        app_ids = [row["app_id"].strip() for row in rows]
    if len(app_ids) != len(set(app_ids)):
        raise RuntimeError("Registry contains duplicate app_id values")
    return app_ids


def map_source_icons() -> dict[str, Path]:
    source_icons: dict[str, Path] = {}
    duplicates: list[str] = []
    for source in SOURCE_ROOT.rglob("*.png"):
        app_id = source.stem
        if app_id in source_icons:
            duplicates.append(app_id)
        source_icons[app_id] = source
    if duplicates:
        raise RuntimeError(f"Duplicate source icon IDs: {', '.join(sorted(set(duplicates)))}")
    return source_icons


def sample_background_color(source: Image.Image) -> tuple[int, int, int]:
    rgba = source.convert("RGBA")
    width, height = rgba.size
    border = max(1, round(min(width, height) * 0.02))
    pixels: list[tuple[int, int, int]] = []
    for x in range(width):
        for y in range(height):
            if x < border or y < border or x >= width - border or y >= height - border:
                red, green, blue, alpha = rgba.getpixel((x, y))
                if alpha >= 128:
                    pixels.append((red, green, blue))
    if not pixels:
        raise RuntimeError("Could not sample an opaque edge/background color")
    channels = zip(*pixels)
    return tuple(sorted(channel)[len(pixels) // 2] for channel in channels)


def resize_centered(source: Image.Image, canvas_size: int, scale: float) -> Image.Image:
    content_size = round(canvas_size * scale)
    resized = source.convert("RGBA").resize(
        (content_size, content_size),
        Image.Resampling.LANCZOS,
    )
    canvas = Image.new("RGBA", (canvas_size, canvas_size), (0, 0, 0, 0))
    offset = (canvas_size - content_size) // 2
    canvas.alpha_composite(resized, (offset, offset))
    return canvas


def create_legacy_icon(
    source: Image.Image,
    size: int,
    background: tuple[int, int, int],
    round_icon: bool,
) -> Image.Image:
    canvas = Image.new("RGBA", (size, size), (*background, 255))
    content = resize_centered(source, size, CONTENT_SCALE)
    canvas.alpha_composite(content)
    if round_icon:
        mask = Image.new("L", (size, size), 0)
        ImageDraw.Draw(mask).ellipse((0, 0, size - 1, size - 1), fill=255)
        canvas.putalpha(mask)
    return canvas if round_icon else canvas.convert("RGB")


def delete_old_icons(res_dir: Path) -> int:
    deleted = 0
    if not res_dir.exists():
        return deleted
    for path in res_dir.rglob("*"):
        if path.is_file() and path.name.startswith("ic_launcher"):
            path.unlink()
            deleted += 1
    return deleted


def write_adaptive_xmls(res_dir: Path) -> None:
    adaptive_dir = res_dir / "mipmap-anydpi-v26"
    adaptive_dir.mkdir(parents=True, exist_ok=True)
    xml = (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        '    <background android:drawable="@color/ic_launcher_background" />\n'
        '    <foreground android:drawable="@mipmap/ic_launcher_foreground" />\n'
        "</adaptive-icon>\n"
    )
    (adaptive_dir / "ic_launcher.xml").write_text(xml, encoding="utf-8")
    (adaptive_dir / "ic_launcher_round.xml").write_text(xml, encoding="utf-8")


def write_background_color(res_dir: Path, background: tuple[int, int, int]) -> None:
    values_dir = res_dir / "values"
    values_dir.mkdir(parents=True, exist_ok=True)
    hex_color = "#%02X%02X%02X" % background
    (values_dir / "ic_launcher_background.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        "<resources>\n"
        f'    <color name="ic_launcher_background">{hex_color}</color>\n'
        "</resources>\n",
        encoding="utf-8",
    )


def generate_app_icons(app_id: str, source_path: Path) -> int:
    with Image.open(source_path) as opened:
        source = opened.convert("RGBA")
        if source.size != (512, 512):
            raise RuntimeError(f"{source_path} is not 512x512")
        background = sample_background_color(source)

    res_dir = TENANT_ICONS_ROOT / app_id / "res"
    deleted = delete_old_icons(res_dir)
    res_dir.mkdir(parents=True, exist_ok=True)

    for density, size in DENSITY_SIZES.items():
        mipmap_dir = res_dir / f"mipmap-{density}"
        mipmap_dir.mkdir(parents=True, exist_ok=True)
        create_legacy_icon(source, size, background, False).save(
            mipmap_dir / "ic_launcher.png",
            optimize=True,
        )
        create_legacy_icon(source, size, background, True).save(
            mipmap_dir / "ic_launcher_round.png",
            optimize=True,
        )
    for size in FOREGROUND_SIZES:
        density = {
            108: "mdpi",
            162: "hdpi",
            216: "xhdpi",
            324: "xxhdpi",
            432: "xxxhdpi",
        }[size]
        resize_centered(source, size, CONTENT_SCALE).save(
            res_dir / f"mipmap-{density}" / "ic_launcher_foreground.png",
            optimize=True,
        )

    write_adaptive_xmls(res_dir)
    write_background_color(res_dir, background)

    play_store = res_dir / "mipmap-xxxhdpi" / "ic_launcher_playstore.png"
    shutil.copy2(source_path, play_store)
    return deleted


def update_manifest() -> None:
    text = MANIFEST.read_text(encoding="utf-8")
    updated = text.replace('android:icon="${appIcon}"', 'android:icon="@mipmap/ic_launcher"')
    updated = updated.replace(
        'android:roundIcon="${appRoundIcon}"',
        'android:roundIcon="@mipmap/ic_launcher_round"',
    )
    if updated == text:
        return
    MANIFEST.write_text(updated, encoding="utf-8")


def update_splash_drawable() -> None:
    text = SPLASH_DRAWABLE.read_text(encoding="utf-8")
    updated = text.replace(
        "@drawable/ic_launcher_bg_gradient",
        "@color/ic_launcher_background",
    )
    if updated == text:
        return
    SPLASH_DRAWABLE.write_text(updated, encoding="utf-8")


def verify(app_ids: list[str]) -> None:
    required = {
        "ic_launcher.png",
        "ic_launcher_round.png",
        "ic_launcher_foreground.png",
    }
    for app_id in app_ids:
        res_dir = TENANT_ICONS_ROOT / app_id / "res"
        for density in DENSITY_SIZES:
            mipmap_dir = res_dir / f"mipmap-{density}"
            for name in required:
                if not (mipmap_dir / name).is_file():
                    raise RuntimeError(f"Missing {app_id}: {mipmap_dir / name}")
        for name in ("ic_launcher.xml", "ic_launcher_round.xml"):
            if not (res_dir / "mipmap-anydpi-v26" / name).is_file():
                raise RuntimeError(f"Missing {app_id}: {name}")
        if not (res_dir / "mipmap-xxxhdpi" / "ic_launcher_playstore.png").is_file():
            raise RuntimeError(f"Missing {app_id}: Play Store icon")


def main() -> None:
    app_ids = read_registry_ids()
    source_icons = map_source_icons()
    missing = sorted(set(app_ids) - set(source_icons))
    unmatched = sorted(set(source_icons) - set(app_ids))
    if missing or unmatched:
        raise RuntimeError(
            f"Registry/source mismatch: missing={missing}, unmatched={unmatched}"
        )

    deleted = 0
    processed = 0
    for app_id in app_ids:
        deleted += generate_app_icons(app_id, source_icons[app_id])
        processed += 1

    update_manifest()
    update_splash_drawable()
    verify(app_ids)

    print("Android launcher icon regeneration complete")
    print(f"Total apps processed: {processed}")
    print(f"Total old icon files deleted: {deleted}")
    print(f"Missing app_ids: {len(missing)}")
    print(f"Unmatched app_ids: {len(unmatched)}")
    print("Skipped app_ids: 0")


if __name__ == "__main__":
    main()
