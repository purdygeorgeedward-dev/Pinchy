#!/usr/bin/env python3
"""Pinchy: make the file manager's background gradient. Needs Pillow.

The colors were sampled from the owner's reference picture (Dec 29, 2026): a soft grey-slate
glow at the right middle that falls off to charcoal at the top left.

Run from anywhere: python3 art/generate-pinchy-background.py
"""
import random
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parent.parent / 'app/src/main/res/drawable-nodpi/pinchy_background_image.png'
WIDTH, HEIGHT = 360, 780
# (distance from the glow, color)
STOPS = [(0.0, (70, 88, 102)), (0.35, (58, 68, 79)), (0.65, (44, 47, 54)), (1.0, (34, 34, 38))]


def color_at(distance):
    for (start, a), (end, b) in zip(STOPS, STOPS[1:]):
        if distance <= end:
            t = (distance - start) / (end - start)
            return [a[i] + (b[i] - a[i]) * t for i in range(3)]
    return list(STOPS[-1][1])


def main():
    random.seed(1)  # The same file every run.
    image = Image.new('RGB', (WIDTH, HEIGHT))
    pixels = image.load()
    for y in range(HEIGHT):
        for x in range(WIDTH):
            dx = (x - WIDTH * 1.0) / (WIDTH * 1.15)
            dy = (y - HEIGHT * 0.5) / (HEIGHT * 0.62)
            color = color_at(min(1.0, (dx * dx + dy * dy) ** 0.5))
            # A little noise, or the slow gradient shows bands on a phone screen.
            noise = random.random() - random.random()
            pixels[x, y] = tuple(max(0, min(255, round(c + noise))) for c in color)
    OUT.parent.mkdir(parents=True, exist_ok=True)
    image.save(OUT, optimize=True)


if __name__ == '__main__':
    main()
