#!/usr/bin/env python3
"""Prints where to tap for a text or a view id, from a uiautomator dump. Fails when it isn't there.

    find.py <dump.xml> <text or id>
"""
import re
import sys
import xml.etree.ElementTree as ET

try:
    nodes = list(ET.parse(sys.argv[1]).getroot().iter('node'))
except ET.ParseError:
    sys.exit(1)
wanted = sys.argv[2]
# the exact spelling first: a screen called "Import" has a button "IMPORT"
for same in (lambda text: text == wanted, lambda text: text.casefold() == wanted.casefold()):
    for node in nodes:
        if any(map(same, (node.get('text', ''), node.get('content-desc', ''), node.get('resource-id', '').split('/')[-1]))):
            left, top, right, bottom = map(int, re.findall(r'\d+', node.get('bounds')))
            print((left + right) // 2, (top + bottom) // 2)
            sys.exit()
sys.exit(1)
