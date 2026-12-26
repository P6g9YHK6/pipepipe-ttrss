#!/usr/bin/env python3
"""Prints which of some texts are on the screen, from a uiautomator dump, sorted and joined by |.

    texts.py <dump.xml> <text>...
"""
import sys
import xml.etree.ElementTree as ET

shown = {node.get('text') for node in ET.parse(sys.argv[1]).getroot().iter('node')}
print('|'.join(sorted(shown & set(sys.argv[2:]))))
