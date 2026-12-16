#!/usr/bin/env bash
# Proves skills on a real 26.3 server with the arbor agent and arbor's scripted client (join_bot.py).
# NOT RUN yet when this was written (the machine's test locks); read it as the plan.
#
#   JAVA_HOME=<jdk 25> MC_SERVER_JAR=<official server.jar> ARBOR_REPO=<arbor checkout> \
#     ARBOR_SERVER_DIR=<empty folder with the accepted eula.txt> scripts/run-skills-test.sh
#
# Run 1: ArborBot (survival, iron pickaxe) breaks an iron ore that the console placed: Mining reaches level 1 with 2 exp.
#   save-all writes it. A second break is NOT saved. The server is then KILLED (kill -9, its own PID): a crash.
# Run 2 (same data): /skills info shows level 1 with 2 exp (the unsaved second break is the documented loss).
#   Admin commands: /skills set (console), /skills top, /skills skill, unknown skill, bad level.
# Loopback only (127.0.0.1), offline mode; the server is stopped by its own PID every time.
# Not covered here (needs real placing, pistons and enchanted tools): placed-block rules, see the unit tests and the README.
set -euo pipefail
HERE="$(cd "$(dirname "$0")/.." && pwd)"
: "${JAVA_HOME:?set JAVA_HOME to a JDK 25}"
: "${MC_SERVER_JAR:?set MC_SERVER_JAR to the official server jar}"
: "${ARBOR_SERVER_DIR:?set ARBOR_SERVER_DIR to the test server folder}"
if [ -z "${ARBOR_REPO:-}" ]; then ARBOR_REPO="$HERE/../arbor"; [ -d "$ARBOR_REPO" ] || ARBOR_REPO="$HERE/../mc-arbor"; fi
ARBOR_REPO="$(cd "$ARBOR_REPO" && pwd)"
DIR="$ARBOR_SERVER_DIR"
PORT="${ARBOR_PORT:-25742}"
source "$ARBOR_REPO/scripts/test-server-lib.sh"

arbor_port_free "$PORT" || { echo "port $PORT is in use; set ARBOR_PORT" >&2; exit 1; }
arbor_prepare_dir "$DIR" "$PORT" 1
rm -f "$DIR"/mods/*.jar
cp "$HERE/build/libs/skills.jar" "$DIR/mods/"
export ARBOR_AGENT="$ARBOR_REPO/build/jars/arbor-agent.jar"
BOT="$ARBOR_REPO/scripts/join_bot.py"
bot() { # name seconds "command": the bot joins, runs one command, leaves (output printed and kept)
  python3 -I "$BOT" "$PORT" "$1" "$(bot_stay "$2")" "--run=$3" > "bot-$1.log" 2>&1 || true
  echo "## $1: /$3"; cat "bot-$1.log"; sleep 5
}
c() { echo "$*" >&3; }
cd "$DIR"
trap arbor_cleanup EXIT

echo "---- run 1: level up by mining, save, then a crash"
start_server console.log
wait_for 'loaded: /skills' 60
wait_for 'Done (' 240
python3 -I "$BOT" "$PORT" ArborBot "$(bot_stay 120)" --events > bot-events.log 2>&1 &
BOTPID=$!
wait_for 'ArborBot joined the game' 60
c "gamemode survival ArborBot"
c "item replace entity ArborBot weapon.mainhand with minecraft:iron_pickaxe"
c "execute at ArborBot run setblock ~1 ~ ~ minecraft:iron_ore"
sleep 2
c 'tellraw ArborBot "arbor-cue break 1 0 0 4"'
wait_for 'ArborBot Mining 0 -> 1' 30
c "save-all flush"
wait_for 'saved skills of 1 player' 30
c "execute at ArborBot run setblock ~1 ~ ~ minecraft:iron_ore"
sleep 2
c 'tellraw ArborBot "arbor-cue break 1 0 0 4"'
sleep 8
echo "kill -9 $PID (a crash, no clean save)"
kill -9 "$PID"; wait "$PID" 2>/dev/null || true
kill "$BOTPID" 2>/dev/null || true
exec 3>&-; rm -f console.in; PID=""
find arbor-data -type f | sort

echo "---- run 2: same data after the crash"
start_server console2.log
wait_for 'Done (' 240
bot ArborBot 9 "skills info"
expect 'got reply: .*Mining - level 1 - 2/10 exp' bot-ArborBot.log "level and exp survived the crash (the unsaved break did not)"
bot ArborBot 9 "skills skill mining"
expect 'got reply: .*Mining: active, max level 100' bot-ArborBot.log "skill details"
bot ArborBot 9 "skills skill fishing"
expect 'got reply: .*No skill called fishing' bot-ArborBot.log "unknown skill refused"
bot ArborBot 9 "skills top mining"
expect 'got reply: .*1\. ArborBot - level 1' bot-ArborBot.log "top list"
bot ArborBot 9 "skills set ArborBot farming 3"
expect 'got reply: .*Unknown|Incorrect|denied' bot-ArborBot.log "a non-operator cannot use /skills set"
c "op ArborBot"
sleep 2
bot ArborBot 9 "skills set ArborBot farming 3"
expect 'got reply: .*Set Farming of ArborBot to level 3' bot-ArborBot.log "admin set"
bot ArborBot 9 "skills set ArborBot farming 9999"
expect 'got reply: .*level must be between 0 and 100' bot-ArborBot.log "level range"
stop_server
grep -E 'skills' console2.log | grep -v hooked | head -30
trap - EXIT
