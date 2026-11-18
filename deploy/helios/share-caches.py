import hashlib
import os
from pathlib import Path

home = Path(os.environ['SOA_HOME'])
source = Path.home() / 'soa-lab2/payara/glassfish/modules'

def digest(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').digest()

originals = {digest(path): path for path in source.rglob('*.jar') if path.is_file()}
count = 0
for cache in (home / 'domains').glob('hr-*/osgi-cache'):
    for path in cache.rglob('*.jar'):
        original = originals.get(digest(path))
        if original is not None and path.stat().st_ino != original.stat().st_ino:
            path.unlink()
            os.link(original, path)
            count += 1
print(f'Shared {count} immutable bundle archives')
