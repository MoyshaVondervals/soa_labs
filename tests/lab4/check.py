# /// script
# requires-python = ">=3.11"
# dependencies = ["zeep==4.3.2"]
# ///
"""From the repository root: uv run tests/lab4/check.py"""

import argparse
import json
from datetime import datetime

import requests
from zeep import Client
from zeep.exceptions import Fault
from zeep.helpers import serialize_object
from zeep.transports import Transport

parser = argparse.ArgumentParser()
parser.add_argument("--base", default="https://localhost:18543")
parser.add_argument("--ca", help="CA bundle (defaults to the lab CA for localhost and system trust for public HTTPS)")
args = parser.parse_args()
base = args.base.rstrip("/")
session = requests.Session()
session.verify = args.ca or (".local/lab3/tls/server.crt" if base.startswith("https://localhost:") else True)
nodes = set()


def record_node(response, **kwargs):
    if response.request.method == "POST" and response.url == base + "/soap/hr":
        nodes.add(response.headers["X-HR-Node"])


session.hooks["response"].append(record_node)
transport = Transport(session=session, timeout=30, operation_timeout=30)
client = Client(base + "/soap/hr?wsdl", transport=transport)
port = client.wsdl.services["HrSoapService"].ports["HrPort"]
assert set(port.binding.all()) == {"getFireLocation", "moveWorker"}
assert port.binding_options["address"] == base + "/soap/hr", port.binding_options
soap = client.service
ns = "{urn:soa:hr:v1}"


def fault(operation, status, *arguments, field=None):
    try:
        operation(*arguments)
    except Fault as exc:
        detail = exc.detail.find(ns + "HrFault")
        assert detail is not None and detail.findtext(ns + "status") == str(status), exc
        assert detail.findtext(ns + "message"), exc
        if field:
            violation = detail.find(ns + "violations")
            assert violation.findtext(ns + "field") == field and violation.findtext(ns + "message")
    else:
        raise AssertionError(f"Expected fault {status}")


def rest(method, path, expected=200, **params):
    response = session.request(method, base + path, params=params, timeout=30, allow_redirects=False)
    assert response.status_code == expected, (method, path, response.status_code, response.text)
    return response


for _ in range(12):
    assert soap.getFireLocation("42") == base + "/api/workers/42?status=FIRED"
assert nodes == {"hr-1", "hr-2"}, nodes
fault(soap.getFireLocation, 400, "abc")
fault(soap.getFireLocation, 400, "9223372036854775808")
fault(soap.getFireLocation, 422, "0", field="id")

worker = {
    "name": "SOAP + & проверка", "coordinates": {"x": 10, "y": 714},
    "salary": 12345.5, "endDate": "2030-01-01T09:00:00+03:00",
    "position": "BAKER", "status": "HIRED",
    "person": {"passportID": None, "eyeColor": "BROWN", "hairColor": "RED",
               "nationality": "USA", "location": {"x": 1.5, "y": 2.5, "z": 3, "name": "A & B"}},
}
created = rest("POST", "/api/workers", 201, worker=json.dumps(worker)).json()
worker_id = str(created["id"])
path = "/api/workers/" + worker_id
try:
    location = soap.getFireLocation(worker_id)
    assert location == base + path + "?status=FIRED"
    assert rest("GET", path).json()["status"] == "HIRED"
    assert rest("PATCH", "/hr/fire/" + worker_id, 307).headers["Location"] == location

    rest("PUT", path + "/organization", assignment=json.dumps({
        "expectedOrganizationId": None, "organizationId": 10}))
    moved = soap.moveWorker(worker_id, "10", "20")
    assert (moved.organizationFrom, moved.organizationTo) == (10, 20)
    assert isinstance(moved.worker, client.get_type(ns + "Worker")._value_class)
    expected = dict(created)
    for key in ("creationDate", "endDate"):
        expected[key] = datetime.fromisoformat(expected[key])
    expected["person"].setdefault("passportID", None)
    assert serialize_object(moved.worker) == expected, moved.worker
    assert rest("GET", path + "/organization").json()["organizationId"] == 20
    fault(soap.moveWorker, 409, worker_id, "10", "20")
finally:
    rest("DELETE", path, 204)
fault(soap.moveWorker, 410, worker_id, "10", "20")
print("Public WSDL/XSD, SOAP address, typed Worker, fire/307, move, faults and both nodes passed:", sorted(nodes))
