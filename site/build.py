#!/usr/bin/env python3
"""Builds the demo: the pages in site/ with the pictures of docs/screens and the version PipePipe is offered.

    site/build.py <output folder>
"""
import datetime
import html
import json
import pathlib
import shutil
import sys

SITE = pathlib.Path(__file__).resolve().parent
ROOT = SITE.parent
out = pathlib.Path(sys.argv[1])

steps = json.loads((SITE / 'steps.json').read_text(encoding='utf-8'))
spots = json.loads((SITE / 'spots.json').read_text(encoding='utf-8'))
titles = {step['id']: step['button'] for step in steps}


def spot(place):
    left, top, width, height = place['box']
    back = place['text'] == 'Navigate up'
    label = 'Back' if back else f"{place['text']}: {titles[place['to']]}"
    return (f'<button type="button" class="spot{" quiet" if back else ""}" data-to="{place["to"]}" hidden '
            f'aria-label="{html.escape(label)}" style="left:{left}%;top:{top}%;width:{width}%;height:{height}%"></button>')


def screen(step):
    name = step['id']
    return f'''<figure id="{name}">
<div class="phone"><picture><source media="(prefers-color-scheme: dark)" srcset="screens/{name}-dark.webp"><img src="screens/{name}-light.webp" alt="{html.escape(step['alt'])}" width="{SIZE[0]}" height="{SIZE[1]}"></picture>
{''.join(map(spot, spots[name]))}</div>
<figcaption>{html.escape(step['text'])}</figcaption>
</figure>'''


def webp_size(file):
    """Width and height of a lossy WebP picture, from its header."""
    data = file.read_bytes()
    start = data.index(b'\x9d\x01\x2a') + 3
    return [int.from_bytes(data[start + i:start + i + 2], 'little') & 0x3fff for i in (0, 2)]


SIZE = webp_size(ROOT / 'docs/screens/settings-light.webp')
values = {
    'version': json.loads((ROOT / 'packages/index.json').read_text(encoding='utf-8'))['plugins'][0]['versionName'],
    'expires': (datetime.datetime.now(datetime.timezone.utc) + datetime.timedelta(days=360)).strftime('%Y-%m-%dT00:00:00Z'),
    'buttons': '\n'.join(f'<li><button type="button" data-step="{s["id"]}">{html.escape(s["button"])}</button></li>' for s in steps),
    'screens': '\n'.join(map(screen, steps)),
}

shutil.rmtree(out, ignore_errors=True)
shutil.copytree(SITE, out, ignore=shutil.ignore_patterns('build.py', '*.json'))
shutil.copytree(ROOT / 'docs/screens', out / 'screens')
shutil.copy(ROOT / 'docs/social-preview.png', out)
shutil.copy(ROOT / 'assets/logo.svg', out)
for page in 'index.html', 'llms.txt', '.well-known/security.txt':
    text = (out / page).read_text(encoding='utf-8')
    for key, value in values.items():
        text = text.replace('{{' + key + '}}', value)
    (out / page).write_text(text, encoding='utf-8')
