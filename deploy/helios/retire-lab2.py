from pathlib import Path
import shutil

account = Path.home()
old = account / 'soa-lab2'
current = account / 'soa-lab3'
source = old / 'payara'
shared = current / 'payara-base'
if not shared.exists():
    if not source.is_dir() or source.is_symlink():
        raise SystemExit('Expected existing Payara installation in ~/soa-lab2/payara')
    source.rename(shared)
    source.symlink_to(shared)
for path in old.iterdir():
    if path.name == 'payara':
        continue
    if path.is_dir() and not path.is_symlink():
        shutil.rmtree(path)
    else:
        path.unlink()
for path in (account / 'soa-proxy', account / 'public_html/soa-client'):
    if path.is_dir() and not path.is_symlink():
        shutil.rmtree(path)
(current / 'run/lab2-retired').touch()
print('Lab 2 retired; Payara libraries moved to ~/soa-lab3/payara-base')
