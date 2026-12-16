#!/usr/bin/env bash
# Proves skills on a real 26.3 server with the arbor agent and arbor's scripted client (join_bot.py).
#
#   JAVA_HOME=<jdk 25> MC_SERVER_JAR=<official server.jar> ARBOR_REPO=<arbor checkout> \
#     ARBOR_SERVER_DIR=<empty folder with the accepted eula.txt> scripts/run-skills-test.sh
#
# Run 1: ArborBot (survival, iron pickaxe) breaks an iron ore that the console placed: Mining reaches level 1 with 2 exp.
#   Then, with every benefit certain (chancePerLevel=100): an ore the bot placed itself pays nothing, also after a piston moved
#   it; young wheat pays nothing; grown wheat pays 1 and is replanted. One more placed ore stays for run 2.
#   save-all writes it. A second break is NOT saved. The server is then KILLED (kill -9, its own PID): a crash.
# Run 2 (same data): /skills info shows level 1 with 2 exp (the unsaved second break is the documented loss).
#   The ore placed before the crash still pays nothing.
#   Admin commands: /skills set (console), /skills top, /skills skill, unknown skill, bad level.
# Loopback only (127.0.0.1), offline mode; the server is stopped by its own PID every time.
# Not covered here: fights (Monster Hunting, Dueling, Strength), see the unit tests and the README.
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
printf 'chancePerLevel=100\nchanceMax=100\nsaveSeconds=86400\n' > "$DIR/config/skills.properties"
export ARBOR_AGENT="$ARBOR_REPO/build/jars/arbor-agent.jar"
export ARBOR_REPO
BOT="$HERE/scripts/skills_bot.py"   # join_bot.py with a survival dig that works on 26.3 (see the file)
bot() { # name seconds "command": the bot joins, runs one command, leaves (output printed and kept)
  python3 -I "$BOT" "$PORT" "$1" "$(bot_stay "$2")" "--run=$3" > "bot-$1.log" 2>&1 || true
  echo "## $1: /$3"; cat "bot-$1.log"; sleep 5
}
c() { echo "$*" >&3; }
cue() { echo "## cue: $*"; c "tellraw ArborBot \"arbor-cue $*\""; }
N=0
block_is() { # dx dy dz block what: waits until that block is at the offset from the bot
  N=$((N + 1))
  for _ in $(seq 1 $(( 10 * ${ARBOR_WAIT_SCALE:-3} ))); do
    c "execute at ArborBot if block ~$1 ~$2 ~$3 $4 run say proof-$N-yes"
    sleep 1
    grep -q "proof-$N-yes" "$LOG" && return 0
  done
  echo "missing: $5" >&2; tail -20 "$LOG" >&2; exit 1
}
skill_is() { # "Mining - level 1 - 2/" what: asks for the levels and checks the newest answer for that skill
  local before name="${1%% - *}"
  before=$(grep -cE "got reply: .*$name - level" bot-events.log || true)
  cue cmd skills info
  for _ in $(seq 1 $(( 10 * ${ARBOR_WAIT_SCALE:-3} ))); do
    [ "$(grep -cE "got reply: .*$name - level" bot-events.log || true)" -gt "$before" ] && break; sleep 1
  done
  grep -E "got reply: .*$name - level" bot-events.log | tail -1 | grep -qF -- "$1" \
    || { echo "missing: $2 (wanted $1)" >&2; grep -E "got reply: .*$name - level" bot-events.log | tail -2 >&2; exit 1; }
  echo "proof: $2 ($1)"
}
cd "$DIR"
on_exit() { # a failed run: keep the logs in ARBOR_FAIL_DIR (if set), then stop the server and WAIT, so nothing writes while the folder is deleted
  local rc=$?
  trap - EXIT
  if [ "$rc" != 0 ]; then
    if [ -n "$PID" ]; then 
      c "execute at ArborBot run data get entity ArborBot SelectedItem"
      c "data get entity ArborBot Pos"
      c "data get entity ArborBot OnGround"
      c "execute at ArborBot if block ~1 ~ ~ minecraft:iron_ore run say the ore is still there"
      sleep 3
    fi
    for f in bot*.log; do [ -f "$f" ] && { echo "---- $f (end)"; grep -v 'chat component' "$f" | tail -40; }; done >&2
    if [ -n "${ARBOR_FAIL_DIR:-}" ]; then mkdir -p "$ARBOR_FAIL_DIR" && cp -- *.log "$ARBOR_FAIL_DIR/" || true; fi
  fi
  local server="$PID"
  arbor_cleanup
  [ -z "$server" ] || wait "$server" 2>/dev/null || true
  exit "$rc"
}
trap on_exit EXIT

echo "---- run 1: level up by mining, save, then a crash"
start_server console.log
wait_for 'loaded: /skills' 60
wait_for 'Done (' 240
python3 -I "$BOT" "$PORT" ArborBot "$(bot_stay 300)" --events > bot-events.log 2>&1 &
BOTPID=$!
wait_for 'ArborBot joined the game' 60
c "difficulty peaceful"
c "gamemode survival ArborBot"
c "item replace entity ArborBot weapon.mainhand with minecraft:iron_pickaxe"
c "execute at ArborBot run setblock ~1 ~ ~ minecraft:iron_ore"
sleep 2
c 'tellraw ArborBot "arbor-cue break 1 0 0 4"'
# three separate proofs, so a failure names the step: the bot got the cue and finished its 4 s dig, the server removed the
# ore, and only then the mod's level-up line
for _ in $(seq 1 $(( 10 * ${ARBOR_WAIT_SCALE:-3} ))); do grep -q 'bot: broke the block' bot-events.log && break; sleep 1; done
grep -q 'bot: broke the block' bot-events.log || { echo "missing: the bot never ran the break cue" >&2; exit 1; }
block_is 1 "" 0 minecraft:air "the server removed the ore the bot dug (survival, iron pickaxe)"
wait_for 'ArborBot Mining 0 -> 1' 30
skill_is "Mining - level 1 - 2/" "a natural iron ore pays 2"

PICK="item replace entity ArborBot weapon.mainhand with minecraft:iron_pickaxe"
place_ore() { # dx dz: the bot itself places an iron ore on the ground at that offset
  c "execute at ArborBot run setblock ~$1 ~ ~$2 minecraft:air"
  c "item replace entity ArborBot weapon.mainhand with minecraft:iron_ore"
  sleep 1
  cue useon "$1" -1 "$2"
  block_is "$1" "" "$2" minecraft:iron_ore "the bot placed an ore at $1 $2"
  c "$PICK"; sleep 1
}
place_ore 2 0
cue break 2 0 0 5
block_is 2 "" 0 minecraft:air "the placed ore broke"
skill_is "Mining - level 1 - 2/" "a placed ore pays nothing"

place_ore 2 0
c "execute at ArborBot run setblock ~2 ~ ~-1 minecraft:piston[facing=south]"
c "execute at ArborBot run setblock ~2 ~ ~-2 minecraft:redstone_block"
block_is 2 "" 1 minecraft:iron_ore "the piston pushed the ore"
cue break 2 0 1 5
block_is 2 "" 1 minecraft:air "the pushed ore broke"
skill_is "Mining - level 1 - 2/" "a placed ore moved by a piston pays nothing"

c "skills set ArborBot farming 3"
sleep 2
skill_is "Farming - level 3 - 0/" "the console can set a level"
c "execute at ArborBot run setblock ~-1 ~-1 ~ minecraft:farmland[moisture=7]"
c "execute at ArborBot run setblock ~-1 ~ ~ minecraft:wheat[age=3]"
sleep 1
cue break -1 0 0
block_is -1 "" 0 minecraft:air "young wheat broke and was not replanted"
skill_is "Farming - level 3 - 0/" "young wheat pays nothing"
c "execute at ArborBot run setblock ~-1 ~-1 ~ minecraft:farmland[moisture=7]"
c "execute at ArborBot run setblock ~-1 ~ ~ minecraft:wheat[age=7]"
sleep 1
cue break -1 0 0
block_is -1 "" 0 'minecraft:wheat[age=0]' "grown wheat was replanted"   # first: the break is handled a tick after the cue
skill_is "Farming - level 3 - 1/" "grown wheat pays 1"

place_ore 0 2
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
python3 -I "$BOT" "$PORT" ArborBot "$(bot_stay 60)" --events > bot-events.log 2>&1 &
BOTPID=$!
wait_for 'ArborBot joined the game' 60
sleep 3
c "item replace entity ArborBot weapon.mainhand with minecraft:iron_pickaxe"
block_is 0 "" 2 minecraft:iron_ore "the ore placed before the crash is still there"
cue break 0 0 2 5
block_is 0 "" 2 minecraft:air "the ore placed before the crash broke"
skill_is "Mining - level 1 - 2/" "the placed marker survived the crash"
cue leave
wait "$BOTPID" 2>/dev/null || true
sleep 3
bot ArborBot 9 "skills info"
expect 'got reply: .*Mining - level 1 - 2/10 exp' bot-ArborBot.log "level and exp survived the crash (the unsaved break did not)"
bot ArborBot 9 "skills skill mining"
expect 'got reply: .*Mining: active, max level 100' bot-ArborBot.log "skill details"
bot ArborBot 9 "skills skill fishing"
expect 'got reply: .*No skill called fishing' bot-ArborBot.log "unknown skill refused"
bot ArborBot 9 "skills top mining"
expect 'got reply: .*1\. ArborBot - level 1' bot-ArborBot.log "top list"
bot ArborBot 9 "skills set ArborBot farming 3"
expect 'got reply: .*command\.unknown\.(argument|command)' bot-ArborBot.log "a non-operator cannot use /skills set"
c "op ArborBot"
sleep 2
bot ArborBot 9 "skills set ArborBot farming 3"
expect 'got reply: .*Set Farming of ArborBot to level 3' bot-ArborBot.log "admin set"
bot ArborBot 9 "skills set ArborBot farming 9999"
expect 'got reply: .*level must be between 0 and 100' bot-ArborBot.log "level range"
stop_server
if grep -E 'threw|Exception' console.log console2.log; then echo "an error is in the server log" >&2; exit 1; fi
grep -E 'skills' console2.log | grep -v hooked | head -30
trap - EXIT
