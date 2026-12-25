#!/usr/bin/env python3
"""Draws the logo: assets/logo.svg in colour, and the white plugin icon that PipePipe shows.

    scripts/logo.py

A pixel television, for PipePipe, with the feed symbol on its screen, for Tiny Tiny RSS.
"""
import math
import os
import struct
import zlib

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
MAROON, WHITE, ORANGE, AMBER, YELLOW = '#6b0f3c', '#ffffff', '#ff6f00', '#ff9000', '#ffa800'

# on a 100 x 100 picture; the television is made of blocks, given as x, y, width, height
BLOCK, LEFT, TOP = 5.67, 16, 36
TELEVISION = [(1, 0, 10, 1), (0, 1, 1, 7), (11, 1, 1, 7), (1, 8, 10, 1), (2, 9, 1, 1), (9, 9, 1, 1),
              (5.5, -1, 1, 1), (4.5, -2, 1, 1), (6.5, -2, 1, 1), (3.5, -3, 1, 1), (7.5, -3, 1, 1)]
RECTS = [(LEFT + x * BLOCK, TOP + y * BLOCK, w * BLOCK, h * BLOCK) for x, y, w, h in TELEVISION]
DOT = (37.5, 73, 4.2)
CORNER = (37.5, 77.2)
WAVES = [(12, 17.5, AMBER), (23, 28.5, ORANGE)]


def svg():
    x, y = CORNER
    shapes = [f'<circle cx="50" cy="50" r="50" fill="{MAROON}"/>']
    shapes += [f'<rect x="{a:.2f}" y="{b:.2f}" width="{w:.2f}" height="{h:.2f}" fill="{WHITE}"/>'
               for a, b, w, h in RECTS]
    shapes.append(f'<circle cx="{DOT[0]}" cy="{DOT[1]}" r="{DOT[2]}" fill="{YELLOW}"/>')
    shapes += [f'<path d="M{x + r1} {y}A{r1} {r1} 0 0 0 {x} {y - r1:g}V{y - r0:g}A{r0} {r0} 0 0 1 {x + r0} {y}Z" '
               f'fill="{colour}"/>' for r0, r1, colour in WAVES]
    return ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">\n  '
            + '\n  '.join(shapes) + '\n</svg>\n')


def white(x, y):
    if any(a <= x < a + w and b <= y < b + h for a, b, w, h in RECTS):
        return True
    if math.hypot(x - DOT[0], y - DOT[1]) <= DOT[2]:
        return True
    right, up = x - CORNER[0], CORNER[1] - y
    return right >= 0 and up >= 0 and any(r0 <= math.hypot(right, up) <= r1 for r0, r1, _ in WAVES)


def icon(size=192, samples=4):
    """The television alone, cut to its own square, white on transparent."""
    side, left, top = 80, 10, 16
    rows = b''
    for j in range(size):
        rows += b'\0'
        for i in range(size):
            hits = sum(white(left + (i + (a + .5) / samples) * side / size, top + (j + (b + .5) / samples) * side / size)
                       for a in range(samples) for b in range(samples))
            rows += bytes((255, 255, 255, hits * 255 // samples ** 2))

    def chunk(kind, data):
        return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data))

    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', size, size, 8, 6, 0, 0, 0))
            + chunk(b'IDAT', zlib.compress(rows, 9)) + chunk(b'IEND', b''))


with open(os.path.join(ROOT, 'assets/logo.svg'), 'w', encoding='utf-8') as file:
    file.write(svg())
with open(os.path.join(ROOT, 'src/main/resources/icon.png'), 'wb') as file:
    file.write(icon())
