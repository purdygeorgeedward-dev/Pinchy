#!/usr/bin/env python3
"""Pinchy: make the launcher icons from pinchy-crab-dancing.png. Needs Pillow.

Run from anywhere: python3 art/generate-pinchy-icons.py
"""
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw

ART = Path(__file__).resolve().parent
RES = ART.parent / 'app/src/main/res'
PLAY_ICON = ART.parent / 'fastlane/metadata/android/en-US/images/icon.png'
DENSITIES = {'mdpi': 1, 'hdpi': 1.5, 'xhdpi': 2, 'xxhdpi': 3, 'xxxhdpi': 4}
BACKGROUND = (255, 255, 255, 255)  # Same as launcher_icon_background in colors.xml.
SUPER = 4  # Draw large, then scale down once.


def load():
    # The first icon, the crab holding a folder. Kept to switch back.
    # image = Image.open(ART / 'pinchy-mascot.png').convert('RGBA')
    # Dec 29, 2026: the owner picked the dancing crab (drawn in pinchy-crab-dancing.svg).
    image = Image.open(ART / 'pinchy-crab-dancing.png').convert('RGBA')
    # The art is very slightly see-through almost everywhere; make it solid.
    alpha = image.getchannel('A').point(lambda a: 255 if a >= 250 else 0 if a <= 4 else a)
    image.putalpha(alpha)
    return image.crop(alpha.getbbox())


def enclosing_circle(image):
    """Center and radius of the smallest circle holding every visible pixel (close enough)."""
    mask = image.getchannel('A').point(lambda a: 255 if a > 16 else 0)
    width, height = mask.size
    pixels = mask.load()
    points = []
    for y in range(height):
        row = [x for x in range(width) if pixels[x, y]]
        if row:
            points += [(row[0], y), (row[-1] + 1, y)]
    x, y = width / 2, height / 2
    for step in range(1, 3000):
        fx, fy = max(points, key=lambda p: (p[0] - x) ** 2 + (p[1] - y) ** 2)
        x += (fx - x) / (step + 1)
        y += (fy - y) / (step + 1)
    radius = max((px - x) ** 2 + (py - y) ** 2 for px, py in points) ** 0.5
    return x, y, radius


def place(mascot, circle, size, radius):
    """A size x size transparent image with the mascot's circle centered, at the given radius."""
    cx, cy, source_radius = circle
    big = size * SUPER
    scale = radius * SUPER / source_radius
    resized = mascot.resize(
        (round(mascot.width * scale), round(mascot.height * scale)), Image.LANCZOS)
    canvas = Image.new('RGBA', (big, big))
    canvas.paste(resized, (round(big / 2 - cx * scale), round(big / 2 - cy * scale)))
    return canvas.resize((size, size), Image.LANCZOS)


def silhouette(image):
    """For themed icons: the bright parts only, so the dark outlines read as gaps."""
    bright = image.convert('L').point(lambda v: 255 if v > 55 else 0)
    result = Image.new('RGBA', image.size, (255, 255, 255, 0))
    result.putalpha(ImageChops.multiply(image.getchannel('A'), bright))
    return result


def main():
    mascot = load()
    circle = enclosing_circle(mascot)
    for name, factor in DENSITIES.items():
        folder = RES / f'mipmap-{name}'
        # Adaptive icon layers are 108 dp; everything stays in the 66 dp safe zone.
        foreground = place(mascot, circle, round(108 * factor), 33 * factor)
        foreground.save(folder / 'launcher_icon_foreground.png', optimize=True)
        silhouette(foreground).save(folder / 'launcher_icon_silhouette.png', optimize=True)
        # Before Android 8 the icon is used as it is, with no backdrop.
        legacy = place(mascot, circle, round(48 * factor), 23 * factor)
        legacy.save(folder / 'launcher_icon.png', optimize=True)
    store = Image.new('RGBA', (512, 512), BACKGROUND)
    store.alpha_composite(place(mascot, circle, 512, 215))
    store.save(PLAY_ICON, optimize=True)


if __name__ == '__main__':
    main()
