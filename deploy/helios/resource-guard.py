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
    result = subprocess.run(['ps', '-ww', '-U', str(os.getuid()), '-o', 'pid,nlwp,command'],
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
    pids = set()
    def include(pidfile, markers):
        try:
            pid = int(pidfile.read_text().strip())
        except (ValueError, OSError):
            return
        if pid not in rows:
            return
        command = rows[pid][1]
        if not ('java' in command.split()[0] or 'haproxy' in command.split()[0]):
            return
        if root.name != 'soa-lab4' or any(marker in command for marker in markers):
            pids.add(pid)
    for name in ('config-service', 'discovery-service', 'worker-1', 'worker-2', 'api-gateway', 'cloud-compact'):
        include(root / f'run/{name}.pid', [f'-Dsoa.home={root} '])
    include(root / 'run/haproxy.pid', [f'-f {root}/haproxy.cfg'])
    include(root / 'run/mule.pid', [f'-Dmule.base={root}/mule-base '])
    for node in (1, 2):
        domain = root / f'domains/hr-{node}'
        include(domain / 'config/pid', [str(domain), str(domain.resolve())])
    return pids


def shutdown(pids, grace=3):
    for pid in pids:
        try:
            os.kill(pid, signal.SIGTERM)
        except ProcessLookupError:
            pass
    remaining = pids
    deadline = time.monotonic() + grace
    while remaining and time.monotonic() < deadline:
        time.sleep(1)
        try:
            remaining &= owned(inventory())
        except (OSError, subprocess.SubprocessError, RuntimeError):
            return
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
        print(f'Resource inventory failed; stopping {root.name} services', flush=True)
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
        shutdown(known, grace=30 if root.name == 'soa-lab4' else 3)
        break
    if count >= args.limit:
        print(f'Thread budget reached: {count}/{args.limit}; stopping {root.name} services', flush=True)
        shutdown(known)
        raise SystemExit(1)
    time.sleep(1)
