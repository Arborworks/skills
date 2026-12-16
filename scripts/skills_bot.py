"""Arbor's scripted client (join_bot.py) with the survival dig fixed for 26.3.

join_bot.py sends STOP_DESTROY_BLOCK as action 2. In the 26.3 jar the actions are START_DESTROY_BLOCK 0,
CHANGE_DESTROY_DIRECTION 1, ABORT_DESTROY_BLOCK 2, STOP_DESTROY_BLOCK 3 (javap of ServerboundPlayerActionPacket$Action),
so its "break <dx> <dy> <dz> <seconds>" cue aborted every survival dig and the block never broke. (Creative breaks need
only START, which is why Arbor's own tests never noticed.) This wrapper replaces the `break` and `stopbreak` cues.

Usage: ARBOR_REPO=<arbor checkout> python3 -I skills_bot.py <port> <name> <seconds> --events
Everything else is join_bot.py's own behaviour. Offline-mode, loopback test servers only.
"""
import importlib.util, os, sys, time

spec = importlib.util.spec_from_file_location("join_bot", os.path.join(os.environ["ARBOR_REPO"], "scripts", "join_bot.py"))
jb = importlib.util.module_from_spec(spec)
sys.modules["join_bot"] = jb
spec.loader.exec_module(jb)

START_DESTROY_BLOCK, STOP_DESTROY_BLOCK = 0, 3
plain_cue = jb.run_cue
sequence = [100]


def target(pos, args):
    return tuple(int(v // 1) + int(d.strip("\"'")) for v, d in zip(pos, args[:3]))


def action(c, number, block):
    # ServerboundPlayerActionPacket: action varint, block pos, direction byte (UP 1), sequence varint
    sequence[0] += 1
    c.send(jb.SB_PLAYER_ACTION, jb.varint(number) + jb.block_pos(*block) + b"\x01" + jb.varint(sequence[0]))


def run_cue(c, cue, entities, args=(), pos=None):
    if cue == "stopbreak":
        x, y, z = target(pos, args)
        action(c, STOP_DESTROY_BLOCK, (x, y, z))
        print("bot: finished the dig at %d, %d, %d" % (x, y, z), flush=True)
    elif cue == "break":
        x, y, z = target(pos, args)
        wait = float(args[3].strip("\"'")) if len(args) > 3 else 0.0
        action(c, START_DESTROY_BLOCK, (x, y, z))
        if wait > 0:
            time.sleep(wait)
            action(c, STOP_DESTROY_BLOCK, (x, y, z))
        print("bot: broke the block at %d, %d, %d" % (x, y, z), flush=True)
    else:
        plain_cue(c, cue, entities, args, pos)


jb.run_cue = run_cue
jb.main()
