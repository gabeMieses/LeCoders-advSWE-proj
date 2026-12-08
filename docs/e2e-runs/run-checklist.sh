#!/usr/bin/env bash
# Runs the 36 steps of docs/E2E-CHECKLIST.md through the client and prints a transcript.
#
# Run from the repository root with the client built (cd client && mvn package). Uses the
# service at POLL_SERVICE_URL (default http://localhost:8080) and a throwaway key folder.
# Compare the transcript with the Expected column of the checklist, e.g.
#   POLL_SERVICE_URL=https://poll-service-478099073947.us-east1.run.app \
#       docs/e2e-runs/run-checklist.sh > docs/e2e-runs/cloud-run-<date>.txt
#
# AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
set -u
export POLL_SERVICE_URL="${POLL_SERVICE_URL:-http://localhost:8080}"
export POLL_CLIENT_HOME="$(mktemp -d)"
JAR="$PWD/client/target/poll-client.jar"
LAST="$POLL_CLIENT_HOME/last.out"
r(){ # r STEP ARGS...
    local step="$1"; shift
    printf '\n--- step %s\n$ poll-client %s\n' "$step" "$*"
    java -jar "$JAR" "$@" > "$LAST" 2>&1; local code=$?
    sed "s#$POLL_CLIENT_HOME#<temp>#" "$LAST"
    printf '[exit %s]\n' "$code"
}
pid(){ sed -nE 's/^Created poll ([0-9]+):.*/\1/p' "$LAST"; }
echo "Service: $POLL_SERVICE_URL"
echo "Started: $(date -u +%Y-%m-%dT%H:%M:%SZ)"
echo "Commit:  $(git rev-parse --short HEAD)"
r 1 --instance alice register
r 2 --instance bob register
printf '\n--- step 3\n'
for f in alice bob; do printf '%s api_key starts %s...\n' $f "$(grep api_key $POLL_CLIENT_HOME/$f.properties | cut -d= -f2 | cut -c1-8)"; done
r 4 --instance alice create "Team lunch?" Tacos Sushi Pizza; P1=$(pid)
r 5 --instance alice show $P1
r 6 --instance bob show $P1
for v in v1 v2 v3 v4; do r 7 --instance alice vote $P1 $v 0 1 2; done
for v in v5 v6 v7; do r 8 --instance bob vote $P1 $v 1 2 0; done
for v in v8 v9; do r 9 --instance bob vote $P1 $v 2 1 0; done
r 10 --instance bob vote $P1 v1 2
r 11 --instance bob vote $P1 v10 7
r 12 --instance bob vote $P1 v10 1 1
r 13 --instance bob vote $P1 v10 abc
r 14 --instance alice results $P1
r 15 --instance bob results $P1 plurality
r 16 --instance bob results $P1 borda
r 17 --instance bob compare $P1
# 20 seconds from now (BSD date on macOS, GNU date on Linux)
CLOSES=$(date -u -v+20S +%Y-%m-%dT%H:%M:%SZ 2>/dev/null || date -u -d '+20 seconds' +%Y-%m-%dT%H:%M:%SZ)
r 18 --instance alice create --method plurality --closes $CLOSES "Closes soon?" Yes No; P2=$(pid)
r 19 --instance bob vote $P2 early 0
r 20 --instance alice create --closes 2020-01-01T00:00:00Z "Past?" Yes No
while [ "$(date -u +%Y-%m-%dT%H:%M:%SZ)" \< "$CLOSES" ]; do sleep 1; done; sleep 2
printf '\n(waited until after %s)\n' "$CLOSES"
r 21 --instance bob vote $P2 late 1
r 22 --instance bob show $P2
r 23 --instance bob simulate $P2 5
r 24 --instance bob results $P2
r 25 --instance alice create "Best pizza topping?" Pepperoni Mushroom Pineapple Olives; P3=$(pid)
r 26 --instance alice simulate $P3 25 --seed 7 --voter-prefix a-
r 27 --instance bob simulate $P3 25 --seed 7 --voter-prefix b-
r 28 --instance bob simulate $P3 3 --seed 7 --voter-prefix b-
r 29 --instance bob compare $P3
r 30 --instance bob delete $P1
r 31 --instance alice delete $P1
r 32 --instance bob show $P1
r 33 --instance alice delete $P1
r 34 --instance carol show $P3
r 35 --instance alice --url http://localhost:9 show $P3
r 36 --instance alice frobnicate
printf '\nIds: P1 = %s, P2 = %s, P3 = %s\n' "$P1" "$P2" "$P3"
echo "Finished: $(date -u +%Y-%m-%dT%H:%M:%SZ)"
rm -rf "$POLL_CLIENT_HOME"
