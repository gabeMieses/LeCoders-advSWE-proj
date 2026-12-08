#!/usr/bin/env bash
# Rehearses the multi-instance demo (issue #40) on one machine.
#
# Three client instances, "laptop-a", "laptop-b" and "laptop-c", each get their own key
# folder, exactly as they would on three separate laptops, and all three cast ballots at the
# same moment. Run from the repository root with the service already running and the client
# built (cd client && mvn package). Set POLL_SERVICE_URL to rehearse against the cloud.
#
# AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
set -u
JAR="$(pwd)/client/target/poll-client.jar"
WORK="$(mktemp -d)"
client() { # client LAPTOP ARGS...: runs the client as if on that laptop
    local laptop="$1"; shift
    POLL_CLIENT_HOME="$WORK/$laptop" java -jar "$JAR" "$@"
}
step() { printf '\n### %s\n' "$*"; }
run() { # run LAPTOP ARGS...: prints the command, its output and its exit code
    local laptop="$1"; shift
    printf '\n[%s]$ poll-client %s\n' "$laptop" "$*"
    client "$laptop" "$@" 2>&1 | sed "s#$WORK#<temp>#"
    printf '[exit %s]\n' "${PIPESTATUS[0]}"
}

echo "Service: ${POLL_SERVICE_URL:-http://localhost:8080}"
echo "Started: $(date -u +%Y-%m-%dT%H:%M:%SZ)"

step "1. Each laptop registers and gets its own API key"
for laptop in laptop-a laptop-b laptop-c; do run "$laptop" register --name "Election Simulator"; done
echo
echo "Saved keys (first 8 characters):"
for laptop in laptop-a laptop-b laptop-c; do
    printf '  %s  %s...\n' "$laptop" "$(grep api_key "$WORK/$laptop/default.properties" | cut -d= -f2 | cut -c1-8)"
done

step "2. Laptop A creates a poll and shares its id"
OUT="$(client laptop-a create "Where should the team offsite be?" Beach Mountains City Lake)"
echo "$OUT"
POLL="$(echo "$OUT" | sed -nE 's/^Created poll ([0-9]+):.*/\1/p')"

step "3. Laptops B and C read the poll by its id"
run laptop-b show "$POLL"
run laptop-c show "$POLL"

step "4. All three laptops cast ballots at the same time (3 x 200 voters, in parallel)"
client laptop-a simulate "$POLL" 200 --seed 11 --voter-prefix a- > "$WORK/a.out" 2>&1 &
client laptop-b simulate "$POLL" 200 --seed 22 --voter-prefix b- > "$WORK/b.out" 2>&1 &
client laptop-c simulate "$POLL" 200 --seed 33 --voter-prefix c- > "$WORK/c.out" 2>&1 &
wait
for laptop in a b c; do printf '\n[laptop-%s] ' "$laptop"; tail -1 "$WORK/$laptop.out"; done

step "5. The same voter cannot vote again through a different laptop"
run laptop-c vote "$POLL" a-1 0

step "6. All three laptops see the same results"
run laptop-a compare "$POLL"
run laptop-b compare "$POLL"
run laptop-c compare "$POLL"

step "7. Only the laptop that created the poll can delete it"
run laptop-b delete "$POLL"
run laptop-c delete "$POLL"
run laptop-a delete "$POLL"
run laptop-c show "$POLL"

echo
echo "Finished: $(date -u +%Y-%m-%dT%H:%M:%SZ)"
rm -rf "$WORK"
