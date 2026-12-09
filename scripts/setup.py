"""Generate disposable local credentials and a matching Keycloak realm."""
import json
import secrets
from pathlib import Path

root = Path(__file__).resolve().parents[1]
config = root / ".local"
config.mkdir(mode=0o700, exist_ok=True)
env = root / ".env"
realm = config / "realm.json"
if env.is_file() and realm.is_file():
    contents = env.read_text()
    if not any(line.startswith("REDIS_PASSWORD=") for line in contents.splitlines()):
        with env.open("a") as output:
            if contents and not contents.endswith("\n"):
                output.write("\n")
            output.write("REDIS_PASSWORD=" + secrets.token_urlsafe(24) + "\n")
    print("Local configuration ready.")
    raise SystemExit(0)
if env.exists() or realm.exists():
    raise SystemExit("Incomplete local configuration. Restore the matching .env and realm.json before continuing.")
passwords = {name: secrets.token_urlsafe(24) for name in ["DB_PASSWORD", "REDIS_PASSWORD", "ALICE_PASSWORD", "BOB_PASSWORD"]}
env.touch(mode=0o600)
env.write_text("".join(f"{k}={v}\n" for k, v in passwords.items()))
client = {"clientId": "seatline-ui", "publicClient": True, "standardFlowEnabled": True,
          "directAccessGrantsEnabled": True, "redirectUris": ["http://localhost:8080/swagger-ui/oauth2-redirect.html"],
          "webOrigins": ["http://localhost:8080"], "attributes": {"pkce.code.challenge.method": "S256"},
          "protocolMappers": [{"name": "api audience", "protocol": "openid-connect", "protocolMapper": "oidc-audience-mapper",
                               "config": {"included.custom.audience": "seatline-api", "access.token.claim": "true"}}]}
users = [{"username": name, "firstName": name.title(), "lastName": "Demo", "email": name+"@example.test",
          "emailVerified": True, "enabled": True,
          "credentials": [{"type": "password", "value": passwords[name.upper()+"_PASSWORD"], "temporary": False}]}
         for name in ["alice", "bob"]]
realm.write_text(json.dumps({"realm": "seatline", "enabled": True, "sslRequired": "none",
                             "clients": [client], "users": users}, indent=2))
print("Created local demo settings. Find alice and bob credentials in .env.")
