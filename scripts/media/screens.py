#!/usr/bin/env python3
"""Turns what capture.sh took into docs/screens/*.webp, for the README and the demo.

    scripts/media/screens.py <capture folder>

Also writes site/spots.json: where to tap on each screen in the demo, and where that leads. A picture
is only replaced when it really changed, as subscriber counts and dates move all the time.
Needs Pillow.
"""
import json
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

from PIL import Image, ImageChops

ROOT = pathlib.Path(__file__).resolve().parents[2]
SPOTS = {
    'settings': [('Test and sync now', 'test')],
    'test': [('OK', 'subscriptions')],
    'subscriptions': [('All', 'feed'), ('Blender Studio', 'channel')],
    'feed': [('Spring', 'watched'), ('Navigate up', 'subscriptions')],
    'watched': [('Navigate up', 'subscriptions')],
    'channel': [('Navigate up', 'subscriptions')],
}
WIDTH = 720
GREY = (153, 153, 153)  # stands in for a picture that did not load
BANNER = .3  # the top of a channel page, always grey: the plugin gives no banner

source = pathlib.Path(sys.argv[1])
target = ROOT / 'docs/screens'
target.mkdir(parents=True, exist_ok=True)


def share(mask):
    """The part of a black and white picture that is white."""
    return mask.histogram()[255] / (mask.width * mask.height)


def box(tree, text, size):
    """Where to tap for a text, in percent of the screen: the smallest thing around it that can be tapped."""
    parents = {child: parent for parent in tree.iter() for child in parent}
    for node in tree.iter('node'):
        if text in (node.get('text'), node.get('content-desc')):
            while node.get('clickable') != 'true' and parents[node].tag == 'node':
                node = parents[node]
            left, top, right, bottom = map(int, re.findall(r'\d+', node.get('bounds')))
            return [round(100 * value, 2) for value in (left / size[0], top / size[1], (right - left) / size[0],
                                                        (bottom - top) / size[1])]
    sys.exit(f"'{text}' is not on the screen")


spots = {}
for name, wanted in SPOTS.items():
    for scheme in 'light', 'dark':
        picture = Image.open(source / f'{name}-{scheme}.png').convert('RGB')
        seen = picture.crop((0, round(picture.height * BANNER) if name == 'channel' else 0, *picture.size))
        missing = share(ImageChops.difference(seen, Image.new('RGB', seen.size, GREY))
                        .convert('L').point(lambda value: 255 if value == 0 else 0))
        if missing > .01:
            sys.exit(f'{name}-{scheme}: a picture did not load ({missing:.1%} is grey)')
        small = picture.resize((WIDTH, round(picture.height * WIDTH / picture.width)), Image.Resampling.LANCZOS)
        file = target / f'{name}-{scheme}.webp'
        if file.exists():
            old = Image.open(file).convert('RGB')
            if old.size == small.size and share(ImageChops.difference(old, small).convert('L')
                                                .point(lambda value: 255 if value > 40 else 0)) < .01:
                print(f'     {file.name} is still right')
                continue
        small.save(file, quality=86, method=6)
        print(f'     {file.name} {file.stat().st_size // 1024} KB')
    tree = ET.parse(source / f'{name}-light.xml').getroot()
    size = Image.open(source / f'{name}-light.png').size
    spots[name] = [{'text': text, 'to': to, 'box': box(tree, text, size)} for text, to in wanted]
(ROOT / 'site/spots.json').write_text(json.dumps(spots, indent=2) + '\n', encoding='utf-8')
