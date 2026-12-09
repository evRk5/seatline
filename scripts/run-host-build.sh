#!/usr/bin/env bash
# Run from the Seatline root with Java 21, Maven and Docker Desktop available.
set -euo pipefail

if command -v py >/dev/null 2>&1; then
    python_cmd=(py -3)
elif command -v python3 >/dev/null 2>&1; then
    python_cmd=(python3)
else
    python_cmd=(python)
fi

compose_config=$(docker compose config --format json)
mvn --version

for module in api gateway; do
    image=$(printf '%s\n' "$compose_config" | "${python_cmd[@]}" -c '
import json
import sys

config = json.load(sys.stdin)
service = sys.argv[1]
print(config["services"][service].get("image") or config["name"] + "-" + service)
' "$module")
    mvn -B -U -f "$module/pom.xml" -DskipTests clean package
    docker build -t "$image" -f - "$module/target" <<'DOCKERFILE'
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY *.jar app.jar
USER 10001
ENTRYPOINT ["java","-jar","app.jar"]
DOCKERFILE
done

docker compose up --no-build -d
docker compose ps
