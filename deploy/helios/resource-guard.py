import argparse
import json
import os
from pathlib import Path
import signal
import subprocess
import time

parser = argparse.ArgumentParser()
parser.add_argument('--stop', action='store_true')
parser.add_argument('--check', type=int)
parser.add_argument('--status', action='store_true')
parser.add_argument('--limit', type=int, default=245)
args = parser.parse_args()
root = Path(os.environ.get('SOA_HOME', str(Path.home() / 'soa-lab3')))
known = set()


def inventory():
    result = subprocess.run(['ps', '-U', str(os.getuid()), '-o', 'pid,nlwp,command'],
                            capture_output=True, text=True, check=True, timeout=3)
    rows = {}
    for line in result.stdout.splitlines():
        parts = line.split(None, 2)
        if len(parts) == 3 and parts[0].isdigit():
            rows[int(parts[0])] = (int(parts[1]), parts[2])
    if os.getpid() not in rows:
        raise RuntimeError('Unexpected ps output: current process missing')
    return rows


def owned(rows):
    candidates = set()
    for name in ('config-service', 'discovery-service', 'worker-1', 'worker-2', 'api-gateway', 'haproxy'):
        path = root / f'run/{name}.pid'
        if path.exists():
            try:
                candidates.add(int(path.read_text().strip()))
            except (ValueError, OSError):
                pass
    for node in (1, 2):
        path = root / f'domains/hr-{node}/config/pid'
        if path.exists():
            try:
                candidates.add(int(path.read_text().strip()))
            except (ValueError, OSError):
                pass
    return {pid for pid in candidates if pid in rows and
            ('java' in rows[pid][1].split()[0] or 'haproxy' in rows[pid][1].split()[0])}


def shutdown(pids):
    for pid in pids:
        try:
            os.kill(pid, signal.SIGTERM)
        except ProcessLookupError:
            pass
    time.sleep(3)
    try:
        remaining = owned(inventory()) & pids
    except (OSError, subprocess.SubprocessError, RuntimeError):
        remaining = pids
    for pid in remaining:
        try:
            os.kill(pid, signal.SIGKILL)
        except ProcessLookupError:
            pass


while True:
    try:
        rows = inventory()
        known = owned(rows)
        count = sum(row[0] for row in rows.values())
    except (OSError, subprocess.SubprocessError, RuntimeError):
        print('Resource inventory failed; stopping lab 3 services', flush=True)
        shutdown(known)
        raise SystemExit(1)
    if args.status:
        print(json.dumps({'threads': count, 'limit': args.limit, 'service_processes': len(known)}))
        break
    if args.check is not None:
        if count + args.check >= args.limit:
            print(f'Insufficient thread budget: {count} + {args.check} >= {args.limit}', flush=True)
            raise SystemExit(1)
        break
    if args.stop:
        shutdown(known)
        break
    if count >= args.limit:
        print(f'Thread budget reached: {count}/{args.limit}; stopping lab 3 services', flush=True)
        shutdown(known)
        raise SystemExit(1)
    time.sleep(1)
