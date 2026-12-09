"""Run against a disposable Compose stack. Uses only the Python standard library."""
import concurrent.futures
import json
import subprocess
import threading
import time
import uuid
from pathlib import Path
from urllib import error, parse, request

ROOT = Path(__file__).resolve().parents[1]
API = "http://localhost:8080/api"
ENV = dict(line.split("=", 1) for line in (ROOT / ".env").read_text().splitlines())


def http(path, token=None, body=None, key=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    if key:
        headers["Idempotency-Key"] = key
    req = request.Request(API + path, None if body is None else json.dumps(body).encode(), headers)
    try:
        with request.urlopen(req, timeout=10) as response:
            return response.status, json.load(response)
    except error.HTTPError as exc:
        return exc.code, exc.read().decode()


def login(user):
    fields = {"grant_type": "password", "client_id": "seatline-ui", "username": user,
              "password": ENV[user.upper()+"_PASSWORD"]}
    url = "http://localhost:8081/realms/seatline/protocol/openid-connect/token"
    with request.urlopen(url, parse.urlencode(fields).encode(), timeout=5) as response:
        return json.load(response)["access_token"]


def eventually(check, seconds=120):
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        try:
            result = check()
            if result:
                return result
        except (OSError, ValueError):
            pass
        time.sleep(1)
    raise AssertionError(f"Timed out waiting for {check}")


def compose(*args):
    return subprocess.check_output(["docker", "compose", *args], cwd=ROOT, text=True)


def sql(statement):
    return compose("exec", "-T", "postgres", "psql", "-v", "ON_ERROR_STOP=1",
                   "-At", "-U", "seatline", "-c", statement)


def main():
    eventually(lambda: http("/shows")[0] == 200)
    users = [eventually(lambda: login("alice")), eventually(lambda: login("bob"))]
    available = [s["seat"] for s in http("/shows/1/seats")[1] if s["available"]]
    a, b, c = available[:3]
    keys = [str(uuid.uuid4()), str(uuid.uuid4())]
    bodies = [{"showId": 1, "seats": labels} for labels in ([a, b], [b, c])]
    assert http("/holds", body=bodies[0], key=keys[0])[0] == 401
    status, invalid = http("/holds", users[0], {"showId": 0, "seats": ["bad"]}, str(uuid.uuid4()))
    assert status == 400
    problem = json.loads(invalid)
    assert problem["code"] == "VALIDATION_FAILED"
    assert {issue["field"] for issue in problem["errors"]} == {"showId", "seats[0]"}
    status, malformed = http("/holds", users[0], bodies[0], "invalid-uuid")
    assert status == 400 and json.loads(malformed)["code"] == "INVALID_REQUEST"
    compose("exec", "-T", "redis", "redis-cli", "SET", "seatmap:1", "broken-json", "EX", "60")
    assert http("/shows/1/seats")[0] == 200
    ttl = int(compose("exec", "-T", "redis", "redis-cli", "PTTL", "seatmap:1").strip())
    assert ttl == -2 or 0 <= ttl <= 2300, ttl
    compose("stop", "redis")
    try:
        status, seats = http("/shows/1/seats")
        assert status == 200 and any(row["seat"] == a for row in seats)
        status, problem = http("/holds", users[0], bodies[0], keys[0])
        assert status == 503 and json.loads(problem)["code"] == "ADMISSION_UNAVAILABLE"
    finally:
        compose("up", "--wait", "-d", "redis")
    # A long-lived sentinel distinguishes commit-triggered eviction from natural TTL expiry.
    cached = json.dumps([{"seat": "SENTINEL", "available": False}])
    compose("exec", "-T", "redis", "redis-cli", "SET", "seatmap:1", cached, "EX", "600")
    assert http("/shows/1/seats")[1] == json.loads(cached)
    start = threading.Barrier(2)

    def reserve(i):
        start.wait(timeout=5)
        return http("/holds", users[i], bodies[i], keys[i])

    with concurrent.futures.ThreadPoolExecutor(2) as pool:
        results = list(pool.map(reserve, range(2)))
    assert sorted(r[0] for r in results) == [201, 409], results
    assert compose("exec", "-T", "redis", "redis-cli", "EXISTS", "seatmap:1").strip() == "0"
    winner = next(i for i, r in enumerate(results) if r[0] == 201)
    assert json.loads(results[1-winner][1])["code"] == "SEAT_UNAVAILABLE"
    token = users[winner]
    booking = str(uuid.UUID(results[winner][1]["id"]))
    path = "/holds/" + booking
    assert http("/holds", token, bodies[winner], keys[winner])[1] == results[winner][1]
    assert http("/holds", token, bodies[1-winner], keys[winner])[0] == 409
    assert http(path, users[1-winner])[0] == 404
    assert http(path+"/tickets", users[1-winner])[0] == 404
    other = c if winner == 0 else a
    status, spare = http("/holds", token, {"showId": 1, "seats": [other]}, str(uuid.uuid4()))
    assert status == 201
    spare_id = str(uuid.UUID(spare["id"]))
    sql(f"UPDATE holds SET expires_at=now()-interval '1 second' WHERE id='{spare_id}'")
    assert http("/holds", token, {"showId": 1, "seats": [other]}, str(uuid.uuid4()))[0] == 201
    assert http("/holds/"+spare_id+"/demo-checkout", token, {})[0] == 409
    compose("stop", "worker")
    try:
        assert http(path+"/demo-checkout", token, {})[0] == 200
        assert http(path+"/demo-checkout", token, {})[0] == 200
        assert http(path+"/tickets", token) == (200, [])
    finally:
        compose("start", "worker")
    tickets = eventually(lambda: http(path+"/tickets", token)[1])
    assert sorted(t["seat"] for t in tickets) == sorted(bodies[winner]["seats"])
    # Force a duplicate publication of the same event.
    # Verify durable ticket identity directly after the consumer drains its group.
    sql(f"UPDATE outbox SET published=false WHERE booking='{booking}'")
    eventually(lambda: sql(f"SELECT published FROM outbox WHERE booking='{booking}'").strip() == "t")
    def caught_up():
        rows = compose("exec","-T","kafka","/opt/kafka/bin/kafka-consumer-groups.sh",
                       "--bootstrap-server","localhost:9092","--group","ticket-issuance-v1","--describe")
        parts = [row.split() for row in rows.splitlines() if row.startswith("ticket-issuance-v1 ")]
        return parts and all(row[5] == "0" for row in parts)
    eventually(caught_up)
    assert http(path+"/tickets", token)[1] == tickets
    # An unknown booking follows the retry path. Malformed UUIDs bypass retries.
    # Match this run's values, even if the disposable stack has older dead letters.
    unknown = str(uuid.uuid4())
    malformed = "invalid-" + unknown
    source = "seatline.booking-confirmed.v1"
    kafka_cli = ["docker", "compose", "exec", "-T", "kafka"]
    subprocess.run(kafka_cli + ["/opt/kafka/bin/kafka-console-producer.sh",
                   "--bootstrap-server", "localhost:9092", "--topic", source],
                   cwd=ROOT, input=unknown+"\n"+malformed+"\n", text=True, check=True)
    eventually(caught_up)
    output = compose("exec", "-T", "kafka", "/opt/kafka/bin/kafka-console-consumer.sh",
                     "--bootstrap-server", "localhost:9092", "--topic", source+".dlt",
                     "--from-beginning", "--timeout-ms", "5000")
    assert {unknown, malformed}.issubset(output.splitlines()), output
    print("PASS: booking race, ownership, expiry, recovery, duplicate delivery and dead letters")


if __name__ == "__main__":
    main()
