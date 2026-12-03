"""Correlate public REST calls with SOAPAction and the Payara node in HAProxy logs."""
import argparse
from concurrent.futures import ThreadPoolExecutor
import http.client
import json
import ssl
import subprocess
import uuid
from urllib.parse import urlencode

parser = argparse.ArgumentParser()
parser.add_argument("--port", type=int, default=18543)
parser.add_argument("--helios-user", help="Check the public soa-lab4 deployment and read HAProxy traces over SSH")
args = parser.parse_args()
if args.helios_user:
    if not (args.helios_user.startswith("s") and args.helios_user[1:].isdigit()):
        parser.error("--helios-user expects a student login such as s408992")
    host, port = "se.ifmo.ru", 443
    origin = "https://" + host
    prefix = f"/~{args.helios_user}/soa-lab4"
    tls = ssl.create_default_context()
    log_command = ["ssh", "-o", "BatchMode=yes", "-p", "2222", args.helios_user + "@helios.cs.ifmo.ru",
                   "tail -n 400 ~/soa-lab4/logs/haproxy.log"]
else:
    host, port = "127.0.0.1", args.port
    origin, prefix = f"https://localhost:{port}", ""
    tls = ssl.create_default_context(cafile=".local/lab3/tls/server.crt")
    log_command = ["docker", "compose", "-f", "docker/lab3/compose.yaml", "logs", "--since", "2m", "haproxy"]
base = origin + prefix


def request(method, path, expected, *, query=None, soap=None, accept="application/json", data=None):
    connection = http.client.HTTPSConnection(host, port, context=tls, timeout=30)
    target = prefix + path + ("?" + urlencode(query) if query else "")
    try:
        connection.request(method, target, data, {"Origin": origin, "Accept": accept})
        response = connection.getresponse()
        body = response.read()
        status = response.status
        accepted = expected if isinstance(expected, tuple) else (expected,)
        assert status in accepted, (method, path, status, body)
        headers = response.headers
    finally:
        connection.close()
    if soap:
        assert headers["Access-Control-Allow-Origin"] == origin, headers
        assert headers["Access-Control-Expose-Headers"] == "Location"
        trace = str(uuid.UUID(headers["X-HR-Trace"]))
        node = headers["X-HR-Node"]
        assert node in {"hr-1", "hr-2"}
        log = subprocess.check_output(log_command, encoding="utf-8")
        matches = [line for line in log.splitlines() if trace in line]
        tokens = ["POST /soap/hr HTTP/", "urn:soa:hr:v1/" + soap, "hr_nodes/" + node]
        assert len(matches) == 1 and all(token in matches[0] for token in tokens), matches
        print(f"{method} {path} -> SOAP {soap} -> {node} -> REST {status}  [{trace}]")
    if body:
        assert headers.get_content_type() == "application/json"
    result = json.loads(body) if body else None
    if status >= 400:
        assert result["path"] == path and result["status"] == status and result["message"]
    return headers, result


_, error = request("PATCH", "/hr/fire/0", 422, soap="getFireLocation")
assert error["violations"] == [{"field": "id", "message": "must be greater than 0"}]
request("PATCH", "/hr/fire/42", 406, accept="text/xml")
request("PATCH", "/hr/fire/42", 415, data=b"unexpected")
worker = {"name": "Mule + &", "coordinates": {"x": 3, "y": 2}, "salary": 15.25,
          "position": "BAKER", "status": "HIRED", "endDate": None,
          "person": {"eyeColor": "BROWN", "hairColor": "RED", "passportID": None,
                     "nationality": None, "location": None}}
_, created = request("POST", "/api/workers", 201, query={"worker": json.dumps(worker)})
wid = created["id"]
path = f"/api/workers/{wid}"
try:
    request("PUT", path + "/organization", 200, query={"assignment": json.dumps(
        {"expectedOrganizationId": None, "organizationId": 10})})
    move = f"/hr/move/{wid}/10/20"
    _, moved = request("POST", move, 200, soap="moveWorker")
    assert moved == {"worker": created, "organizationFrom": 10, "organizationTo": 20}, moved
    assert request("GET", path + "/organization", 200)[1]["organizationId"] == 20
    request("POST", move, 409, soap="moveWorker")
    with ThreadPoolExecutor(max_workers=2) as pool:
        attempts = [pool.submit(request, "POST", f"/hr/move/{wid}/20/{dest}", (200, 409)) for dest in (10, 30)]
        results = [attempt.result()[1] for attempt in attempts]
    assert sorted(result.get("status", 200) for result in results) == [200, 409], results
    winner = next(result for result in results if "organizationTo" in result)
    assert winner["organizationFrom"] == 20 and winner["worker"] == created
    assert request("GET", path + "/organization", 200)[1]["organizationId"] == winner["organizationTo"]
    headers, body = request("PATCH", f"/hr/fire/{wid}", 307, soap="getFireLocation")
    assert body is None and headers["Location"] == base + path + "?status=FIRED"
    assert request("GET", path, 200)[1]["status"] == "HIRED"
    _, fired = request("PATCH", headers["Location"][len(base):], 200)
    assert fired == dict(created, status="FIRED")
finally:
    request("DELETE", path, 204)
request("POST", f"/hr/move/{wid}/10/20", 410, soap="moveWorker")
