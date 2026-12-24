#!/usr/bin/env python3
"""Runs ticket checks on an Android emulator and keeps the evidence. See SKILL.md."""
import argparse
import csv
import datetime
import json
import os
import re
import shlex
import shutil
import subprocess
import sys
import time
from pathlib import Path
from urllib.parse import urlparse

KIT = Path(__file__).resolve().parent
REPO = KIT.parents[2]
QUEUE = KIT / "queue.csv"
JOURNEYS = REPO / "app" / "src" / "journeysTest"
RESULTS = Path(os.environ.get("VERIFY_RESULTS_DIR", KIT / "results"))
STATE = RESULTS / "state.json"
PACKAGE = "org.wikipedia.dev"
RECORDING = "/sdcard/verify-ticket.mp4"
SNAPSHOTS = {"Emulator, signed out": "signed-out", "Test account": "test-account"}
OUTCOMES = ("reproduced", "correct", "blocked")


def fail(message):
    sys.exit(f"error: {message}")


def run(command, check=True, timeout=120):
    try:
        done = subprocess.run(command, capture_output=True, text=True, errors="replace", timeout=timeout)
    except FileNotFoundError:
        fail(f"'{command[0]}' is not installed or not on PATH")
    except subprocess.TimeoutExpired:
        fail(f"timed out: {' '.join(command)}")
    if check and done.returncode:
        fail(f"{' '.join(command)}\n{(done.stderr or done.stdout).strip()}")
    return done.stdout.strip()


def device():
    lines = [line.split() for line in run(["adb", "devices"]).splitlines()[1:]]
    ready = [parts[0] for parts in lines if len(parts) > 1 and parts[1] == "device"]
    wanted = os.environ.get("ANDROID_SERIAL")
    if wanted:
        if wanted not in ready:
            fail(f"ANDROID_SERIAL is {wanted}, which is not connected")
        return wanted
    if len(ready) != 1:
        fail(f"need exactly one running device, found {len(ready)}. Set ANDROID_SERIAL to choose one")
    return ready[0]


def adb(serial, *args, **options):
    return run(["adb", "-s", serial, *args], **options)


def emulator(serial):
    if not serial.startswith("emulator-"):
        fail("snapshots work only on an emulator")


def read_state():
    return json.loads(STATE.read_text()) if STATE.exists() else {"builds": {}, "active": None}


def write_state(state):
    RESULTS.mkdir(parents=True, exist_ok=True)
    STATE.write_text(json.dumps(state, indent=2))


def queue():
    with QUEUE.open(newline="", encoding="utf-8") as source:
        return list(csv.DictReader(source))


def ticket(ticket_id):
    row = next((row for row in queue() if row["id"] == ticket_id), None)
    return row or fail(f"{ticket_id} is not in queue.csv")


def attempts(ticket_id):
    files = sorted((RESULTS / ticket_id).glob("attempt-*/attempt.json"))
    return [json.loads(path.read_text()) for path in files]


def installed_build(serial):
    package = adb(serial, "shell", "dumpsys", "package", PACKAGE)
    updated = re.search(r"lastUpdateTime=(.+)", package)
    version = re.search(r"versionName=(\S+)", package)
    if not updated or not version:
        fail(f"{PACKAGE} is not installed. Run: kit.py install")
    return updated.group(1).strip(), version.group(1)


def doctor(_):
    for tool in ("adb", "android", "git"):
        print(f"{'ok     ' if shutil.which(tool) else 'MISSING'} {tool}")
    if not shutil.which("adb"):
        fail("install the Android SDK platform tools first")
    serial = device()
    print(f"ok      device {serial}, Android {adb(serial, 'shell', 'getprop', 'ro.build.version.release')}")
    updated, version = installed_build(serial)
    commit = read_state()["builds"].get(updated)
    print(f"ok      app {version}")
    print(f"ok      built from {commit}" if commit else "MISSING app was not installed with kit.py install")
    if serial.startswith("emulator-"):
        names = adb(serial, "emu", "avd", "snapshot", "list")
        for name in SNAPSHOTS.values():
            print(f"{'ok     ' if re.search(rf'(?m)(^|\s){name}(\s|$)', names) else 'MISSING'} snapshot {name}")
    skew = clock_skew(serial)
    print(f"{'ok     ' if skew < 120 else 'WRONG  '} device clock is {skew} seconds off")


def clock_skew(serial):
    return abs(int(adb(serial, "shell", "date", "+%s")) - int(time.time()))


def wait_for_clock(serial):
    for _ in range(15):
        if clock_skew(serial) < 120:
            return True
        time.sleep(2)
    return False


def install(_):
    serial = device()
    gradlew = REPO / ("gradlew.bat" if os.name == "nt" else "gradlew")
    environment = {**os.environ, "ANDROID_SERIAL": serial}
    if subprocess.run([str(gradlew), ":app:installDevDebug"], cwd=REPO, env=environment).returncode:
        fail("the build or install failed")
    commit = run(["git", "-C", str(REPO), "rev-parse", "--short=12", "HEAD"])
    if run(["git", "-C", str(REPO), "status", "--porcelain", "--untracked-files=no"]):
        commit += "+local-changes"
    updated, version = installed_build(serial)
    state = read_state()
    state["builds"][updated] = commit
    write_state(state)
    print(f"installed {version} from {commit}. Save the snapshots again: old ones hold the old build")


def snapshot(args):
    serial = device()
    emulator(serial)
    reply = adb(serial, "emu", "avd", "snapshot", args.action, args.name, timeout=300)
    if "KO" in reply:
        fail(f"could not {args.action} snapshot {args.name}: {reply}")
    if args.action == "load":
        adb(serial, "wait-for-device")
    print(f"snapshot {args.name}: {args.action} done")


def next_tickets(args):
    shown = 0
    rows = sorted(queue(), key=lambda row: row["pilot"] != "yes")
    for row in rows:
        if args.group and args.group.lower() not in row["group"].lower():
            continue
        if not args.group and row["group"] not in SNAPSHOTS:
            continue
        if verdict(row)[0] != "Not finished":
            continue
        pilot = " [pilot]" if row["pilot"] == "yes" else ""
        print(f"{row['id']}{pilot} ({row['group']}, {len(attempts(row['id']))}/{row['attempts']} attempts) {row['title']}")
        print(f"    check: {row['what_to_check']}")
        shown += 1
        if shown == args.count:
            break
    if not shown:
        print("nothing left to run in this group")


def begin(args):
    row = ticket(args.ticket)
    state = read_state()
    if state["active"]:
        fail(f"an attempt is still open for {state['active']['ticket']}. Finish it with kit.py end")
    if not (JOURNEYS / f"{args.ticket}.journey.xml").exists():
        fail(f"write app/src/journeysTest/{args.ticket}.journey.xml first")
    serial = device()
    name = args.snapshot or SNAPSHOTS.get(row["group"])
    if serial.startswith("emulator-") and name:
        snapshot(argparse.Namespace(action="load", name=name))
    updated, version = installed_build(serial)
    commit = state["builds"].get(updated)
    if not commit:
        fail("the installed app was not built with kit.py install, so its commit is unknown. "
             "Install it, then save the snapshots again")
    if not wait_for_clock(serial):
        fail("the device clock is wrong, which breaks secure connections. Turn on automatic time, "
             "then save the snapshot again")
    number = len(list((RESULTS / args.ticket).glob("attempt-*"))) + 1
    folder = RESULTS / args.ticket / f"attempt-{number:02d}"
    folder.mkdir(parents=True)
    adb(serial, "logcat", "-c", check=False)
    adb(serial, "shell", "rm", "-f", RECORDING)
    pid = adb(serial, "shell", f"nohup screenrecord --time-limit 180 {RECORDING} >/dev/null 2>&1 & echo $!")
    state["active"] = {
        "ticket": args.ticket, "attempt": number, "folder": folder.name, "serial": serial, "recorder": pid,
        "commit": commit, "app": version, "snapshot": name,
        "android": adb(serial, "shell", "getprop", "ro.build.version.release"),
        "model": adb(serial, "shell", "getprop", "ro.product.model"),
        "started": datetime.datetime.now().astimezone().isoformat(timespec="seconds"),
    }
    write_state(state)
    print(f"{args.ticket} attempt {number} started. Evidence folder: {folder}")


def open_page(args):
    host = urlparse(args.url).hostname or ""
    if not host.endswith(".wikipedia.org") or not args.url.startswith("https://"):
        fail("only https links to wikipedia.org open in the app")
    adb(device(), "shell", "am", "start", "-W", "-a", "android.intent.action.VIEW",
        "-n", f"{PACKAGE}/org.wikipedia.page.PageActivity", "-d", shlex.quote(args.url))
    print(f"opened {args.url}")


def end(args):
    state = read_state()
    active = state["active"] or fail("no attempt is open")
    serial = active["serial"]
    folder = RESULTS / active["ticket"] / active["folder"]
    screenshot = folder / "final.png"
    run(["android", "screen", "capture", f"--device={serial}", f"--output={screenshot}"], check=False)
    run(["android", "layout", f"--device={serial}", "--pretty", f"--output={folder / 'layout.json'}"], check=False)
    if active["recorder"].isdigit():
        adb(serial, "shell", "kill", "-INT", active["recorder"], check=False)
        time.sleep(2)
    adb(serial, "pull", RECORDING, str(folder / "recording.mp4"), check=False)
    (folder / "logcat.txt").write_text(adb(serial, "logcat", "-d", check=False), encoding="utf-8")
    if args.outcome != "blocked" and not (screenshot.exists() and screenshot.stat().st_size):
        fail("no final screenshot was saved, so this attempt can only end as blocked")
    active.pop("folder")
    active.pop("recorder")
    active.update(outcome=args.outcome, note=args.note)
    (folder / "attempt.json").write_text(json.dumps(active, indent=2, ensure_ascii=False), encoding="utf-8")
    state["active"] = None
    write_state(state)
    if not (folder / "recording.mp4").exists():
        print("warning: no recording was saved")
    print(f"{active['ticket']} attempt {active['attempt']}: {args.outcome}. {verdict(ticket(active['ticket']))[0]}")


def verdict(row):
    """Returns the result for a ticket and the action it suggests."""
    done = attempts(row["id"])
    outcomes = [attempt["outcome"] for attempt in done]
    tested = [outcome for outcome in outcomes if outcome != "blocked"]
    needed = int(row["attempts"])
    if "reproduced" in tested and len(tested) >= min(needed, 3):
        return "Reproduced", {
            "Needs reproduction": "Change to Still valid",
            "Still valid": "Verdict confirmed",
        }.get(row["current_verdict"], "Do not close: the problem is still there")
    if len(tested) >= needed and "reproduced" not in tested:
        return "Not reproduced", {
            "Needs reproduction": "Ask the reporter to retest. Not proof of a fix",
            "Still valid": "Recheck the routine and the verdict",
        }.get(row["current_verdict"], "A person can close it after checking the code evidence")
    if outcomes[-2:] == ["blocked", "blocked"]:
        return "Blocked", done[-1]["note"]
    return "Not finished", ""


def report(_):
    rows = []
    for row in queue():
        done = attempts(row["id"])
        if not done:
            continue
        result, action = verdict(row)
        outcomes = [attempt["outcome"] for attempt in done]
        rows.append({
            "id": row["id"], "title": row["title"], "result": result,
            "reproduced": outcomes.count("reproduced"), "correct": outcomes.count("correct"),
            "blocked": outcomes.count("blocked"), "audit_verdict": row["current_verdict"],
            "expected": row["expected"], "suggested_action": action,
            "commit": ", ".join(sorted({attempt["commit"] for attempt in done})),
            "android": ", ".join(sorted({attempt["android"] for attempt in done})), "last_note": done[-1]["note"],
        })
    if not rows:
        fail("no attempts recorded yet")
    with (RESULTS / "summary.csv").open("w", newline="", encoding="utf-8") as target:
        writer = csv.DictWriter(target, fieldnames=list(rows[0]))
        writer.writeheader()
        writer.writerows(rows)
    for row in rows:
        surprise = "  <-- not what the pilot expected" if (
            row["expected"] and row["result"] in ("Reproduced", "Not reproduced")
            and row["result"] != row["expected"]) else ""
        print(f"{row['id']}: {row['result']} ({row['reproduced']} reproduced, {row['correct']} correct, "
              f"{row['blocked']} blocked). {row['suggested_action']}{surprise}")
    print(f"saved {RESULTS / 'summary.csv'}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    commands.add_parser("doctor", help="check the setup").set_defaults(action_function=doctor)
    commands.add_parser("install", help="build and install the dev app").set_defaults(action_function=install)
    command = commands.add_parser("snapshot", help="save or load an emulator snapshot")
    command.add_argument("action", choices=("save", "load"))
    command.add_argument("name", choices=tuple(SNAPSHOTS.values()))
    command.set_defaults(action_function=snapshot)
    command = commands.add_parser("next", help="list tickets still to run, pilot first")
    command.add_argument("count", nargs="?", type=int, default=10)
    command.add_argument("--group", help="part of a group name, such as 'account' or 'special'")
    command.set_defaults(action_function=next_tickets)
    command = commands.add_parser("begin", help="load the snapshot and start recording one attempt")
    command.add_argument("ticket")
    command.add_argument("--snapshot", choices=tuple(SNAPSHOTS.values()))
    command.set_defaults(action_function=begin)
    command = commands.add_parser("open", help="open a Wikipedia link in the app")
    command.add_argument("url")
    command.set_defaults(action_function=open_page)
    command = commands.add_parser("end", help="save the evidence and outcome of the open attempt")
    command.add_argument("outcome", choices=OUTCOMES)
    command.add_argument("note", help="what was seen, in one sentence")
    command.set_defaults(action_function=end)
    commands.add_parser("report", help="summarise every result").set_defaults(action_function=report)
    args = parser.parse_args()
    args.action_function(args)


if __name__ == "__main__":
    main()
