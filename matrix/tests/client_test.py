"""Test na een installatie: inloggen, federatie staat uit, en alle drie de bridge-bots reageren.
Draait in de Synapse-container: python /tmp/t.py <servernaam> <gebruiker> <wachtwoord>
"""
import json, time, urllib.request, sys
B = "http://localhost:8008/_matrix/client/v3"
S, USER, PASSWORD = sys.argv[1], sys.argv[2], sys.argv[3]
failures = []
def call(method, path, body=None, token=None):
    req = urllib.request.Request(B + path, method=method, data=json.dumps(body).encode() if body is not None else None,
                                 headers={"Content-Type": "application/json", **({"Authorization": "Bearer " + token} if token else {})})
    try:
        return json.load(urllib.request.urlopen(req))
    except urllib.error.HTTPError as e:
        return {"error": e.code, "body": e.read().decode()[:300]}
tok = call("POST", "/login", {"type": "m.login.password", "identifier": {"type": "m.id.user", "user": USER}, "password": PASSWORD})["access_token"]
print("inloggen gelukt")
if call("GET", "/../../federation/v1/version").get("error") != 404:
    failures.append("federatie staat aan")
# Met voorvoegsel, zodat de bots ook antwoorden als er al een beheerkamer bestaat.
for bot, cmd in [("whatsappbot", "!wa help"), ("metabot", "!fb help"), ("signalbot", "!signal help")]:
    room = call("POST", "/createRoom", {"invite": [f"@{bot}:{S}"], "is_direct": True, "preset": "trusted_private_chat"}, tok)["room_id"]
    for _ in range(20):
        members = call("GET", f"/rooms/{room}/joined_members", token=tok).get("joined", {})
        if f"@{bot}:{S}" in members: break
        time.sleep(1)
    print(bot, "neemt deel:", f"@{bot}:{S}" in members)
    if f"@{bot}:{S}" not in members:
        failures.append(f"{bot} neemt niet deel")
    sent = call("PUT", f"/rooms/{room}/send/m.room.message/t{time.time()}", {"msgtype": "m.text", "body": cmd}, tok)["event_id"]
    sent_ts = call("GET", f"/rooms/{room}/event/{sent}", token=tok)["origin_server_ts"]
    time.sleep(8)
    msgs = call("GET", f"/rooms/{room}/messages?dir=b&limit=10", token=tok).get("chunk", [])
    replies = [m for m in reversed(msgs) if m["type"] == "m.room.message" and m["sender"] == f"@{bot}:{S}"
               and m["origin_server_ts"] > sent_ts]
    for m in replies:
        print("  ", (m["content"].get("body") or "")[:160].replace("\n", " | "))
    if not replies:
        failures.append(f"{bot} antwoordt niet op '{cmd}'")
if failures:
    sys.exit("MISLUKT: " + "; ".join(failures))
print("alles in orde")
