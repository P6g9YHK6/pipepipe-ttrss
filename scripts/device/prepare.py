#!/usr/bin/env python3
"""Writes the PipePipe settings that make it load the plugin, as if it had been installed. For the device test.

    prepare.py <PipePipe preferences> <plugin.json> <output folder> [<plugin settings as JSON>]
"""
import json
import os
import sys
from xml.sax.saxutils import escape

preferences, manifest, out, settings = [*sys.argv[1:], ""][:4]
plugin = json.load(open(manifest, encoding='utf-8'))


def write(name, values):
    with open(os.path.join(out, name), 'w', encoding='utf-8') as file:
        file.write("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n")
        for key, value in values.items():
            file.write(f'<string name="{key}">{escape(value)}</string>\n')
        file.write('</map>\n')


text = open(preferences, encoding='utf-8').read()
with open(os.path.join(out, 'preferences.xml'), 'w', encoding='utf-8') as file:
    file.write(text.replace('</map>', '<boolean name="plugins_enabled" value="true" />\n'
                                # "Always update", or a second refresh within 5 minutes does nothing
                                '<string name="feed_update_threshold_key">0</string>\n</map>'))
write('plugins.xml', {'installed': json.dumps([{
    'pluginId': plugin['pluginId'], 'name': plugin['name'], 'versionCode': plugin['versionCode'],
    'versionName': plugin['versionName'], 'author': plugin['author'], 'publicKey': 'x',
    'repositoryUrl': 'https://example.org/index.json', 'fileName': 'test.ppp'}])})
write('settings.xml', json.loads(settings) if settings else {
    'url': 'https://10.0.2.2:8443', 'user': 'admin',
    'proxy_user': 'gate', 'proxy_password': 'kéy', 'category': "L'été"})
