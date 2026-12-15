"""Verify a fictional sign-up against a local Java process. No network provider."""
import http.cookiejar
import json
import secrets
from pathlib import Path
from urllib.request import build_opener, HTTPCookieProcessor, ProxyHandler, Request

client = build_opener(ProxyHandler({}), HTTPCookieProcessor(http.cookiejar.CookieJar()))
base = "http://127.0.0.1:18081/api/v1/"
def submit(route, values, status):
    with client.open(base+"csrf", timeout=8) as res:
        token = json.load(res)
    req = Request(base+route, data=json.dumps(values).encode(), headers={
        "Content-Type":"application/json",token["headerName"]:token["token"]})
    with client.open(req,timeout=12) as res:
        assert res.status == status

email = secrets.token_hex(10)+"@example.test"
submit("auth/register",dict(name="Test Candidate",email=email,password=secrets.token_urlsafe(24)),201)
message = next(p for p in (Path.home()/".careerflow/mail").glob("*.txt") if email in p.read_text())
try:
    submit("auth/verify",dict(token=message.read_text().split("Code: ")[1].strip()),204)
finally:
    message.unlink()
print("Verified loopback-only account mail and code redemption.")
