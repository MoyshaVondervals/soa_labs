import hashlib
import os
from pathlib import Path
import sys
import tempfile

home = Path(os.environ['SOA_HOME'])
source = Path(os.environ['PAYARA_HOME']) / 'glassfish/modules'
if len(sys.argv) != 2 or sys.argv[1] not in ('hr-1', 'hr-2'):
    raise SystemExit('Expected an offline domain name (hr-1 or hr-2)')
cache = home / 'domains' / sys.argv[1] / 'osgi-cache'

def digest(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').digest()

originals = {digest(path): path for path in source.rglob('*.jar') if path.is_file()}
count = 0
for path in cache.rglob('*.jar'):
    if not path.is_file() or path.is_symlink():
        continue
    original = originals.get(digest(path))
    if original is None or path.samefile(original) or path.stat().st_dev != original.stat().st_dev:
        continue
    with tempfile.TemporaryDirectory(dir=path.parent) as staging:
        linked = Path(staging) / 'bundle.jar'
        os.link(original, linked)
        os.replace(linked, path)
        count += 1
print(f'Shared {count} immutable bundle archives')
