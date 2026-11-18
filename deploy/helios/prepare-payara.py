import os
from pathlib import Path
import shutil

source = Path.home() / 'soa-lab2/payara'
target = Path(os.environ['PAYARA_HOME'])

def clone(src, dst):
    dst.mkdir(exist_ok=True)
    for path in src.iterdir():
        output = dst / path.name
        if path.is_dir() and path.name in ('bin', 'glassfish', 'config', 'lib', 'client'):
            clone(path, output)
        elif src.name in ('config', 'bin', 'client'):
            if path.is_dir():
                shutil.copytree(path, output, dirs_exist_ok=True)
            else:
                shutil.copy2(path, output)
        elif not output.exists():
            output.symlink_to(path)

clone(source, target)
