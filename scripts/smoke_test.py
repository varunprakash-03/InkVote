"""Checks a running stack from the outside: website, API, database and face service together.

    python scripts/smoke_test.py http://localhost:5173

Uses only the standard library. Creates an election and a voter, so run it on a test database.
Reads ADMIN_VOTER_ID and ADMIN_PASSWORD from the environment.
"""

import json
import os
import struct
import sys
import urllib.error
import urllib.request
import uuid
import zlib

BASE = sys.argv[1].rstrip("/")


def call(method, path, body=None, token=None, content_type="application/json"):
    data = json.dumps(body).encode() if isinstance(body, dict) else body
    headers = {"Content-Type": content_type}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    request = urllib.request.Request(BASE + path, data, headers, method=method)
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            status, raw = response.status, response.read()
    except urllib.error.HTTPError as error:
        status, raw = error.code, error.read()
    try:
        return status, json.loads(raw)
    except ValueError:
        return status, raw


def check(name, result, expected):
    status, body = result
    if status != expected:
        sys.exit(f"FAIL {name}: expected {expected}, got {status}: {body}")
    print(f"ok   {name}")
    return body


def blank_png(size=200):
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

    rows = (b"\0" + b"\x80" * size * 3) * size
    header = struct.pack(">IIBBBBB", size, size, 8, 2, 0, 0, 0)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", zlib.compress(rows)) + chunk(b"IEND", b"")


def upload(path, field, files, token, content_type="image/png"):
    body = b"".join(
        f'--X\r\nContent-Disposition: form-data; name="{field}"; filename="file"\r\n'
        f"Content-Type: {content_type}\r\n\r\n".encode() + data + b"\r\n" for data in files) + b"--X--\r\n"
    return call("POST", path, body, token, "multipart/form-data; boundary=X")


page = check("website loads", call("GET", "/dashboard"), 200)
assert b'id="root"' in page
check("API needs a login", call("GET", "/api/voter/status"), 401)

admin = check("admin logs in", call("POST", "/api/auth/login", {
    "voterId": os.environ.get("ADMIN_VOTER_ID", "ADMIN001"), "password": os.environ["ADMIN_PASSWORD"]}), 200)["token"]
election = check("admin creates an election", call("POST", "/api/admin/elections", {"title": "Smoke test"}, admin), 201)
base = f"/api/admin/elections/{election['id']}"
place = check("admin adds a constituency",
              call("POST", "/api/admin/constituencies", {
                  "state": "Smoke State", "name": "Smoke " + uuid.uuid4().hex[:8]}, admin), 201)
party = check("admin adds a party", call("POST", base + "/parties", {"partyName": "Test"}, admin), 201)
for name in ("First", "Second"):
    candidate = check(f"admin adds candidate {name}",
                      call("POST", base + "/candidates", {
                          "name": name, "partyId": party["id"], "constituencyId": place["id"]}, admin), 201)
check("admin starts the election", call("POST", base + "/start", token=admin), 200)

voter = {"voterId": "SMOKE-" + uuid.uuid4().hex[:8].upper(), "password": uuid.uuid4().hex, "fullName": "Smoke Test",
         "constituencyId": place["id"]}
check("someone who is not on the voter list cannot register", call("POST", "/api/auth/register", voter), 403)
roll = f"voter_id,full_name,state,constituency\n{voter['voterId']},Smoke Test,{place['state']},{place['name']}\n"
imported = check("admin imports the voter list",
                 upload("/api/admin/voter-roll/import", "file", [roll.encode()], admin, "text/csv"), 200)
assert imported["added"] == 1
check("voter registers", call("POST", "/api/auth/register", voter), 201)
token = check("voter logs in", call("POST", "/api/auth/login", voter), 200)["token"]
check("voter is kept out of admin pages", call("GET", "/api/admin/stats", token=token), 403)
check("face service rejects a photo without a face", upload("/api/face/register", "image", [blank_png()], token), 422)
check("a liveness check needs a registered face", call("POST", "/api/face/challenge", token=token), 409)
check("vote without face verification is refused",
      call("POST", f"/api/elections/{election['id']}/votes", {"candidateId": candidate["id"]}, token), 403)
check("admin ends the election", call("POST", base + "/end", token=admin), 200)
results = check("voter sees the results", call("GET", f"/api/elections/{election['id']}/results", token=token), 200)
assert results["constituencies"][0]["votersOnList"] == 1
receipt = check("anyone can check a receipt",
                call("POST", "/api/public/receipts/check", {"code": "0000-0000-0000-0000-0000"}), 200)
assert receipt["status"] == "NOT_FOUND"
assert check("ballot audit runs", call("GET", base + "/audit", token=admin), 200)["valid"]
print("Smoke test passed")
