#!/usr/bin/env python3
"""Generate a deterministic 3-page CBZ archive for the Emaki E8-04 RC smoke run.

Usage: python tools/release/make_smoke_archive.py <output.cbz>
Requires Pillow (PIL) with a default font supporting basic Latin text.
"""
import io
import sys
import zipfile
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont


def make_page(index: int, background: tuple[int, int, int]) -> bytes:
    size = (900, 1350)
    image = Image.new("RGB", size, background)
    draw = ImageDraw.Draw(image)
    draw.rectangle([32, 32, size[0] - 32, size[1] - 32], outline=(245, 240, 232), width=10)
    draw.rectangle([70, 70, size[0] - 70, size[1] - 70], outline=(176, 58, 46), width=4)
    font = ImageFont.load_default(size=180)
    label = f"PAGE {index}"
    box = draw.textbbox((0, 0), label, font=font)
    x = (size[0] - (box[2] - box[0])) // 2
    y = (size[1] - (box[3] - box[1])) // 2 - 40
    draw.text((x, y), label, fill=(245, 240, 232), font=font)
    sub_font = ImageFont.load_default(size=64)
    subtitle = "EMAKI RC SMOKE"
    sub_box = draw.textbbox((0, 0), subtitle, font=sub_font)
    draw.text(((size[0] - (sub_box[2] - sub_box[0])) // 2, y + 260), subtitle, fill=(226, 190, 120), font=sub_font)
    buffer = io.BytesIO()
    image.save(buffer, format="JPEG", quality=88)
    return buffer.getvalue()


def main() -> int:
    if len(sys.argv) != 2:
        print(__doc__)
        return 2
    output = Path(sys.argv[1])
    output.parent.mkdir(parents=True, exist_ok=True)
    colors = [(38, 48, 72), (46, 72, 58), (86, 48, 40)]
    comic_info = (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        "<ComicInfo>\n"
        "  <Title>Emaki RC Smoke</Title>\n"
        "  <Writer>Emaki RC</Writer>\n"
        "  <PageCount>3</PageCount>\n"
        "</ComicInfo>\n"
    )
    with zipfile.ZipFile(output, "w", compression=zipfile.ZIP_STORED) as archive:
        for index, color in enumerate(colors, start=1):
            info = zipfile.ZipInfo(f"{index:03d}.jpg", date_time=(2026, 12, 25, 0, 0, 0))
            archive.writestr(info, make_page(index, color))
        info = zipfile.ZipInfo("ComicInfo.xml", date_time=(2026, 12, 25, 0, 0, 0))
        archive.writestr(info, comic_info.encode("utf-8"))
    print(f"wrote {output} ({output.stat().st_size} bytes)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
