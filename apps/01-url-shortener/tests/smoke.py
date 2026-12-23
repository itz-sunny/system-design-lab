#!/usr/bin/env python3
"""Run against Docker Compose or a port-forwarded Kubernetes Service. No dependencies."""
import concurrent.futures
import json
import os
import time
import uuid
from datetime import datetime, timezone, timedelta
from urllib.error import HTTPError
from urllib.request import Request, build_opener, HTTPRedirectHandler

BASE = os.getenv("BASE_URL", "http://localhost:8080").rstrip("/")
class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None

def request(path, body=None):
    payload = json.dumps(body).encode() if body is not None else None
    req = Request(BASE + path, data=payload, headers={"Content-Type": "application/json"} if payload else {})
    try:
        res = build_opener(NoRedirect).open(req, timeout=15)
    except HTTPError as exc:
        res = exc
    with res:
        return res.status, res.headers, res.read()

def create(alias=None, expires=None, url="https://example.com/articles/design"):
    return request("/api/urls", {"longUrl": url, "customAlias": alias, "expiresAt": expires})

def check(actual, expected, name):
    assert actual == expected, f"{name}: expected {expected!r}, got {actual!r}"
    print("PASS", name)

def iso(date):
    return date.isoformat().replace("+00:00", "Z")

def main():
    check(request("/healthz")[0], 200, "UI health")
    status, _, body = request("/v3/api-docs")
    check(status, 200, "OpenAPI JSON through Nginx")
    spec = json.loads(body)
    assert spec["openapi"].startswith("3.")
    check(spec["info"]["title"], "Linksmith URL Shortener API", "OpenAPI title")
    for path, method, expected in [("/api/urls", "post", ["201","400","409","503"]),
                                    ("/api/urls/{code}", "get", ["200","404"]),
                                    ("/r/{code}", "get", ["302","404","410"])]:
        responses = spec["paths"][path][method]["responses"]
        assert all(code in responses for code in expected), (path, responses)
    check(request("/swagger-ui/index.html")[0], 200, "Swagger UI through Nginx")
    check(request("/v3/api-docs/swagger-config")[0], 200, "Swagger configuration")
    status, _, body = create()
    check(status, 201, "create generated code")
    data = json.loads(body)
    code = data["code"]
    status, headers, _ = request(data["shortPath"])
    check(status, 302, "redirect status")
    check(headers["Location"], data["longUrl"], "redirect destination")
    assert "no-store" in headers.get("Cache-Control", "")
    check(request("/api/urls/" + code)[0], 200, "look up mapping")
    check(request("/r/missing-" + uuid.uuid4().hex)[0], 404, "unknown code")
    check(create(url="javascript:alert(1)")[0], 400, "unsafe scheme")
    check(create(expires=iso(datetime.now(timezone.utc) - timedelta(seconds=30)))[0], 400, "reject past expiry")

    alias = "race-" + uuid.uuid4().hex[:14]
    with concurrent.futures.ThreadPoolExecutor(max_workers=12) as pool:
        statuses = list(pool.map(lambda _: create(alias)[0], range(12)))
    check(statuses.count(201), 1, "exactly one custom alias allocation")
    check(statuses.count(409), 11, "eleven conflicting aliases")

    expiry = iso(datetime.now(timezone.utc) + timedelta(seconds=4))
    status, _, body = create(expires=expiry)
    check(status, 201, "create expiring link")
    path = json.loads(body)["shortPath"]
    time.sleep(5)
    check(request(path)[0], 410, "expired link")
    print("All smoke tests passed.")

if __name__ == "__main__":
    main()
