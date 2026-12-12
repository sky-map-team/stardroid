#!/usr/bin/env python3
"""App Store Connect customer reviews: list unanswered, or post a reply.

  asc_reviews.py list [--all]          JSON of reviews (unanswered only by default)
  asc_reviews.py reply <reviewId> <text>

Auth: the ASC API key the Fastfile uses (ASC_KEY_ID / ASC_ISSUER_ID below, key at
APP_STORE_CONNECT_KEY_PATH or ~/.appstoreconnect/private_keys). Stdlib + openssl only.
"""
import base64, json, os, subprocess, sys, time, urllib.error, urllib.parse, urllib.request

KEY_ID = "8XZ54P8LKA"
ISSUER_ID = "5d668d96-b7d1-41e4-aacc-8fb07cc2aba3"
BUNDLE_ID = "io.penterakt.skymap"
KEY_PATH = os.environ.get("APP_STORE_CONNECT_KEY_PATH") or os.path.expanduser(
    f"~/.appstoreconnect/private_keys/AuthKey_{KEY_ID}.p8")
API = "https://api.appstoreconnect.apple.com/v1"


def b64(b):
    return base64.urlsafe_b64encode(b).rstrip(b"=").decode()


def der_to_raw(der):
    # ECDSA DER SEQUENCE{INTEGER r, INTEGER s} -> 64-byte r||s
    i = 2 + (der[1] & 0x7F if der[1] & 0x80 else 0)
    parts = []
    for _ in range(2):
        n = der[i + 1]
        parts.append(der[i + 2:i + 2 + n].lstrip(b"\0").rjust(32, b"\0"))
        i += 2 + n
    return b"".join(parts)


def token():
    head = b64(json.dumps({"alg": "ES256", "kid": KEY_ID, "typ": "JWT"}).encode())
    body = b64(json.dumps({"iss": ISSUER_ID, "exp": int(time.time()) + 600,
                           "aud": "appstoreconnect-v1"}).encode())
    msg = f"{head}.{body}".encode()
    der = subprocess.run(["openssl", "dgst", "-sha256", "-sign", KEY_PATH],
                         input=msg, capture_output=True, check=True).stdout
    return f"{head}.{body}.{b64(der_to_raw(der))}"


def call(method, url, payload=None):
    req = urllib.request.Request(
        url if url.startswith("http") else API + url, method=method,
        data=json.dumps(payload).encode() if payload else None,
        headers={"Authorization": f"Bearer {token()}", "Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(req) as r:
            return json.load(r)
    except urllib.error.HTTPError as e:
        sys.exit(f"HTTP {e.code}: {e.read().decode()}")


def app_id():
    q = urllib.parse.urlencode({"filter[bundleId]": BUNDLE_ID})
    return call("GET", f"/apps?{q}")["data"][0]["id"]


def list_reviews(include_answered):
    q = urllib.parse.urlencode({"include": "response", "limit": 200, "sort": "-createdDate"})
    url = f"/apps/{app_id()}/customerReviews?{q}"
    out = []
    while url:
        page = call("GET", url)
        for r in page["data"]:
            a = r["attributes"]
            answered = bool(r["relationships"]["response"].get("data"))
            if answered and not include_answered:
                continue
            out.append({"id": r["id"], "rating": a["rating"], "title": a["title"],
                        "body": a["body"], "reviewer": a["reviewerNickname"],
                        "territory": a["territory"], "date": a["createdDate"],
                        "answered": answered})
        url = page.get("links", {}).get("next")
    print(json.dumps(out, indent=2, ensure_ascii=False))


def reply(review_id, text):
    res = call("POST", "/customerReviewResponses", {"data": {
        "type": "customerReviewResponses", "attributes": {"responseBody": text},
        "relationships": {"review": {"data": {"type": "customerReviews", "id": review_id}}}}})
    print("posted", res["data"]["id"], res["data"]["attributes"]["state"])


if __name__ == "__main__":
    a = sys.argv[1:]
    if a[:1] == ["list"]:
        list_reviews("--all" in a)
    elif a[:1] == ["reply"] and len(a) == 3:
        reply(a[1], a[2])
    else:
        sys.exit(__doc__)
