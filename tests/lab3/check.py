import argparse
import concurrent.futures
import json
import re
import ssl
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


parser = argparse.ArgumentParser()
parser.add_argument('--base', default='https://localhost:18543')
parser.add_argument('--ca', default='.local/lab3/tls/server.crt')
parser.add_argument('--worker-nodes', type=int, default=2)
parser.add_argument('--hr-nodes', type=int, default=2)
parser.add_argument('--concurrency', type=int, default=32)
args = parser.parse_args()
base = args.base.rstrip('/')
context = ssl.create_default_context()
context.load_verify_locations(cafile=args.ca)
opener = urllib.request.build_opener(urllib.request.HTTPSHandler(context=context), NoRedirect())


def call(path, method='GET', params=None, expected=200):
    url = base + path
    if params:
        url += '?' + urllib.parse.urlencode(params, doseq=True)
    request = urllib.request.Request(url, method=method, headers={'Accept': 'application/json'})
    try:
        response = opener.open(request, timeout=30)
    except urllib.error.HTTPError as error:
        response = error
    with response:
        body = response.read()
        assert response.code == expected, (method, path, response.code, body.decode(errors='replace'))
        return response.headers, json.loads(body) if body else None


def raw(path):
    with opener.open(base + path, timeout=30) as response:
        return response.read()


workers = {call('/api/workers')[0].get('X-Worker-Instance') for _ in range(24)}
assert None not in workers and len(workers) == args.worker_nodes, workers
hr_nodes = {call('/hr/fire/1', 'PATCH', expected=307)[0].get('X-HR-Node') for _ in range(24)}
assert hr_nodes == {f'hr-{node}' for node in range(1, args.hr_nodes + 1)}, hr_nodes
location = call('/hr/fire/1', 'PATCH', expected=307)[0]['Location']
assert location == base + '/api/workers/1?status=FIRED', location
for path in ['/hr/fire/0', '/hr/move/1/0/20']:
    method = 'PATCH' if '/fire/' in path else 'POST'
    _, error = call(path, method, expected=422)
    assert error['violations'] and error['status'] == 422, error
call('/hr/fire/abc', 'PATCH', expected=400)
call('/hr/move/1/10/10', 'POST', expected=409)

worker = {
    'name': 'Лаба 3 + & ? / : % проверка',
    'coordinates': {'x': 10, 'y': 714},
    'salary': 12345.5,
    'endDate': '2030-01-01T09:00:00+03:00',
    'position': 'BAKER',
    'status': 'HIRED',
    'person': {'passportID': None, 'eyeColor': 'BROWN', 'hairColor': 'RED',
               'nationality': 'USA', 'location': {'x': 1.5, 'y': 2.5, 'z': 3, 'name': 'A + B & C'}},
}
encode = lambda value: json.dumps(value, ensure_ascii=False, separators=(',', ':'))
headers, created = call('/api/workers', 'POST', {'worker': encode(worker)}, expected=201)
worker_id = created['id']
try:
    assert headers['Location'] == base + '/api/workers/' + str(worker_id), headers['Location']
    _, page = call('/api/workers', params={
        'filter': ['id:eq:' + str(worker_id), 'name:contains:+ & ? / : %'],
        'sort': ['salary:desc', 'name:asc'], 'page': 1, 'size': 1,
    })
    assert page['totalItems'] == 1 and page['items'][0] == created, page
    call('/api/workers/' + str(worker_id) + '/organization', 'PUT', {
        'assignment': encode({'expectedOrganizationId': None, 'organizationId': 10})})
    _, moved = call('/hr/move/' + str(worker_id) + '/10/20', 'POST')
    assert moved['worker'] == created and moved['organizationFrom'] == 10 and moved['organizationTo'] == 20, moved
    with concurrent.futures.ThreadPoolExecutor(max_workers=args.concurrency) as pool:
        results = list(pool.map(lambda _: call('/hr/move/' + str(worker_id) + '/10/30', 'POST', expected=409), range(64)))
    assert all(result[1]['status'] == 409 for result in results)
    call('/api/workers/' + str(worker_id), 'PATCH', {'status': 'FIRED'})
    _, fired = call('/api/workers/' + str(worker_id))
    assert fired['status'] == 'FIRED' and fired['salary'] == created['salary'] and fired['position'] == created['position'], fired
finally:
    call('/api/workers/' + str(worker_id), 'DELETE', expected=204)

for spec in ['worker-service.yaml', 'hr-service.yaml']:
    assert raw('/docs/' + spec) == (Path('docs/openapi') / spec).read_bytes(), spec
html = raw('/')
assert b'<!doctype html>' in html.lower()
for asset in re.findall(rb'(?:src|href)="([^"<>]+\.(?:js|css))"', html):
    assert raw('/' + asset.decode().removeprefix('./').lstrip('/')), asset
assert json.loads(raw('/config.json'))['hrBaseUrl'] == './'
try:
    with opener.open(base.replace('https://', 'http://', 1) + '/api/workers', timeout=5) as response:
        assert response.status >= 400, 'Unencrypted HTTP request was accepted'
except urllib.error.HTTPError as error:
    assert error.code >= 400 or (error.code in (301, 302, 307, 308) and error.headers.get('Location', '').startswith('https://'))
except (urllib.error.URLError, OSError):
    pass
assert b'SwaggerUIBundle' in raw('/docs/swagger-ui.html')
print(json.dumps({'worker_nodes': sorted(workers), 'hr_nodes': sorted(hr_nodes),
                  'checks': 'CRUD, query encoding, filtering, pagination, remote EJB errors, move, fire, concurrency, unchanged OpenAPI, UI assets, HTTPS only'}, ensure_ascii=False))
