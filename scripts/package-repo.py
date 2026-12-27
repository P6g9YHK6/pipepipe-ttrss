#!/usr/bin/env python3
"""Signs a plugin package and writes it with its index.json into packages/, where PipePipe gets it.

    scripts/package-repo.py <package.ppp> <signing key>

The key is an Ed25519 key in PEM form. PipePipe remembers it at the first install and refuses
updates signed with another one, so it must never change. Needs OpenSSL 3.
"""
import base64
import hashlib
import json
import pathlib
import subprocess
import sys
import tempfile
import zipfile

package, key = map(pathlib.Path, sys.argv[1:])
repo = pathlib.Path(__file__).resolve().parent.parent / 'packages'


def openssl(*arguments):
    return subprocess.run(['openssl', *map(str, arguments)], check=True, capture_output=True).stdout


manifest = json.loads(zipfile.ZipFile(package).read('plugin.json'))
content = package.read_bytes()
index_file = repo / 'index.json'
old = json.loads(index_file.read_text(encoding='utf-8')) if index_file.exists() else {}
# the DER form ends with the 32 bytes of the key itself
public = openssl('pkey', '-in', key, '-pubout', '-outform', 'DER')[-32:]
public_text = base64.b64encode(public).decode()
for entry in old.get('plugins', []):
    if entry['publicKey'] != public_text:
        sys.exit('This is not the key of the published package: PipePipe would refuse the update')
    if entry['versionCode'] >= manifest['versionCode']:
        sys.exit('The published package is as new: PipePipe would not offer this one')

with tempfile.TemporaryDirectory() as folder:
    digest = pathlib.Path(folder, 'digest')
    signature = pathlib.Path(folder, 'signature')
    public_file = pathlib.Path(folder, 'public.pem')
    digest.write_bytes(hashlib.sha256(content).digest())
    openssl('pkeyutl', '-sign', '-rawin', '-inkey', key, '-in', digest, '-out', signature)
    openssl('pkey', '-in', key, '-pubout', '-out', public_file)
    openssl('pkeyutl', '-verify', '-rawin', '-pubin', '-inkey', public_file, '-in', digest, '-sigfile', signature)
    signature_text = base64.b64encode(signature.read_bytes()).decode()

name = f"pipepipe-ttrss-{manifest['versionCode']}.ppp"
for previous in repo.glob('*.ppp'):
    previous.unlink()
(repo / name).write_bytes(content)
index_file.write_text(json.dumps({
    'formatVersion': 1,
    'name': 'pipepipe-ttrss',
    'plugins': [{
        **{field: manifest[field] for field in
           ('pluginId', 'name', 'versionCode', 'versionName', 'apiVersion', 'author', 'description')},
        'package': name,
        'sha256': hashlib.sha256(content).hexdigest(),
        'signature': signature_text,
        'publicKey': public_text,
    }],
    'revoked': old.get('revoked', []),
}, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')
print(f"{name} {manifest['versionName']} signed")
