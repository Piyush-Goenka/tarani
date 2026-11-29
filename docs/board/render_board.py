#!/usr/bin/env python3
"""Linear-style task board for the Co-helper build.

Cards live in tasks/CH-XX-<slug>.md and start with a frontmatter block:

    ---
    id: CH-10
    title: Screen serializer
    status: todo
    priority: P0
    lane: android-a11y
    suggested_owner: teammate-a
    owner: none
    estimate: M
    depends_on: [CH-02]
    owns_paths: [android/app/src/main/java/com/cohelper/a11y/screen/]
    ---

Statuses: backlog, todo, in_progress, in_review, blocked, done.

Commands (the board folder defaults to the folder this script lives in):

    python3 render_board.py                       render BOARD.md and print problems
    python3 render_board.py status                print who is doing what, step progress and last update
    python3 render_board.py watch [--every 30]    keep BOARD.md fresh and print a line whenever the board changes
    python3 render_board.py ready [--lane LANE]   list cards whose dependencies are all done
    python3 render_board.py claim CH-10 agent:x   take a card (atomic; refuses if not ready)
    python3 render_board.py set CH-10 in_review --note "tests pass"
    python3 render_board.py log CH-10 "message"   append a line to the card's Log section
    python3 render_board.py check                 exit 1 if the board has problems

Only the Python 3 standard library is used.
"""
from __future__ import annotations

import argparse
import contextlib
import datetime as dt
import os
import re
import sys
import tempfile
import time
from pathlib import Path

STATUSES = ("backlog", "todo", "in_progress", "in_review", "blocked", "done")
PRIORITIES = ("P0", "P1", "P2")
LIST_FIELDS = ("depends_on", "owns_paths")
REQUIRED = ("id", "title", "status", "priority", "lane", "owner")
NO_OWNER = ("", "none")
STEP_RE = re.compile(r"^- \[( |x|X)\] \d+\.", re.M)
LOG_RE = re.compile(r"^- (\d{4}-\d{2}-\d{2}) (\d{2}:\d{2}) (.*)$", re.M)


class BoardError(Exception):
    pass


# ---------------------------------------------------------------- parsing

def split_card(text: str, name: str) -> tuple[list[str], str]:
    if not text.startswith("---\n"):
        raise BoardError(f"{name}: a card must start with a '---' frontmatter line")
    end = text.find("\n---\n", 4)
    if end == -1:
        raise BoardError(f"{name}: the frontmatter is not closed with '---'")
    return text[4:end].split("\n"), text[end + 5:]


def parse_meta(lines: list[str], name: str) -> dict:
    meta: dict = {}
    for raw in lines:
        line = raw.strip()
        if not line:
            continue
        key, sep, value = line.partition(":")
        if not sep:
            raise BoardError(f"{name}: cannot read frontmatter line {raw!r}")
        key, value = key.strip(), value.strip()
        if key in LIST_FIELDS:
            if not (value.startswith("[") and value.endswith("]")):
                raise BoardError(f"{name}: '{key}' must be a list like [A, B]")
            meta[key] = [item.strip() for item in value[1:-1].split(",") if item.strip()]
        else:
            if len(value) >= 2 and value[0] == value[-1] and value[0] in "\"'":
                value = value[1:-1]
            meta[key] = value
    for key in LIST_FIELDS:
        meta.setdefault(key, [])
    return meta


def load_cards(board: Path) -> list[dict]:
    tasks = board / "tasks"
    if not tasks.is_dir():
        raise BoardError(f"no tasks folder at {tasks}")
    cards = []
    for path in sorted(tasks.glob("CH-*.md")):
        lines, body = split_card(path.read_text(encoding="utf-8"), path.name)
        meta = parse_meta(lines, path.name)
        meta["_path"] = path
        meta["_body"] = body
        cards.append(meta)
    return cards


def card_path(board: Path, card_id: str) -> Path:
    matches = sorted((board / "tasks").glob(f"{card_id}-*.md")) + sorted((board / "tasks").glob(f"{card_id}.md"))
    if not matches:
        raise BoardError(f"no card {card_id} in {board / 'tasks'}")
    if len(matches) > 1:
        raise BoardError(f"more than one file for {card_id}: {', '.join(m.name for m in matches)}")
    return matches[0]


# ---------------------------------------------------------------- queries

def by_id(cards: list[dict]) -> dict[str, dict]:
    return {c.get("id", ""): c for c in cards}


def missing_deps(card: dict, index: dict[str, dict]) -> list[str]:
    return [d for d in card["depends_on"] if index.get(d, {}).get("status") != "done"]


def ready_cards(cards: list[dict]) -> list[dict]:
    index = by_id(cards)
    return [c for c in cards if c.get("status") == "todo" and not missing_deps(c, index)]


def sort_key(card: dict) -> tuple:
    prio = card.get("priority")
    return (PRIORITIES.index(prio) if prio in PRIORITIES else len(PRIORITIES), card.get("id", ""))


def step_progress(card: dict) -> tuple[int, int]:
    marks = STEP_RE.findall(card.get("_body", ""))
    return sum(1 for m in marks if m.lower() == "x"), len(marks)


def last_update(card: dict, width: int = 90) -> str:
    body = card.get("_body", "")
    log = body.split("\n## Log", 1)[1] if "\n## Log" in body else ""
    entries = LOG_RE.findall(log)
    if not entries:
        return ""
    _, clock, message = entries[-1]
    message = message if len(message) <= width else message[: width - 3] + "..."
    return f"{clock} {message}"


def overlaps(a: str, b: str) -> bool:
    a, b = a.rstrip("/"), b.rstrip("/")
    return a == b or a.startswith(b + "/") or b.startswith(a + "/")


def find_problems(cards: list[dict]) -> list[str]:
    problems: list[str] = []
    seen: dict[str, str] = {}
    for c in cards:
        name = c["_path"].name
        for key in REQUIRED:
            if not c.get(key):
                problems.append(f"{name}: missing '{key}'")
        if c.get("status") and c["status"] not in STATUSES:
            problems.append(f"{name}: unknown status '{c['status']}'")
        if c.get("priority") and c["priority"] not in PRIORITIES:
            problems.append(f"{name}: unknown priority '{c['priority']}'")
        cid = c.get("id", "")
        if cid in seen:
            problems.append(f"duplicate id {cid} in {name} and {seen[cid]}")
        else:
            seen[cid] = name
        if cid and not (name == f"{cid}.md" or name.startswith(f"{cid}-")):
            problems.append(f"{name}: file name should start with '{cid}-'")
        if c.get("status") in ("in_progress", "in_review") and c.get("owner", "none") in NO_OWNER:
            problems.append(f"{cid}: status {c['status']} but no owner")
    known = set(seen)
    for c in cards:
        for dep in c["depends_on"]:
            if dep not in known:
                problems.append(f"{c.get('id')}: unknown dependency {dep}")
    problems.extend(cycle_problems(cards))
    active = [c for c in cards if c.get("status") == "in_progress"]
    for i, x in enumerate(active):
        for y in active[i + 1:]:
            for p in x["owns_paths"]:
                for q in y["owns_paths"]:
                    if overlaps(p, q):
                        problems.append(f"in-progress cards {x['id']} and {y['id']} overlap on paths {p} and {q}")
    return problems


def cycle_problems(cards: list[dict]) -> list[str]:
    graph = {c.get("id", ""): list(c["depends_on"]) for c in cards}
    state: dict[str, int] = {}
    found: list[str] = []

    def visit(node: str, stack: list[str]) -> None:
        state[node] = 1
        stack.append(node)
        for dep in graph.get(node, []):
            if dep not in graph:
                continue
            if state.get(dep) == 1:
                found.append("dependency cycle: " + " -> ".join(stack[stack.index(dep):] + [dep]))
            elif dep not in state:
                visit(dep, stack)
        stack.pop()
        state[node] = 2

    for node in graph:
        if node not in state:
            visit(node, [])
    return found


# ---------------------------------------------------------------- rendering

def cell(text: str) -> str:
    return str(text).replace("|", "\\|").replace("\n", " ")


def link(card: dict) -> str:
    return f"[{card['id']}](tasks/{card['_path'].name})"


def steps_cell(card: dict) -> str:
    done, total = step_progress(card)
    return f"{done}/{total}" if total else ""


def table(headers: list[str], rows: list[list[str]]) -> list[str]:
    if not rows:
        return ["_None._", ""]
    out = ["| " + " | ".join(headers) + " |", "|" + "---|" * len(headers)]
    out += ["| " + " | ".join(cell(v) for v in row) + " |" for row in rows]
    return out + [""]


def render(board: Path, cards: list[dict]) -> str:
    index = by_id(cards)
    problems = find_problems(cards)
    total = len(cards)
    done = [c for c in cards if c.get("status") == "done"]
    p0 = [c for c in cards if c.get("priority") == "P0"]
    p0_done = [c for c in p0 if c.get("status") == "done"]
    count = {s: sum(1 for c in cards if c.get("status") == s) for s in STATUSES}
    ready = sorted(ready_cards(cards), key=sort_key)
    waiting = sorted([c for c in cards if c.get("status") == "todo" and c not in ready], key=sort_key)

    def of(status: str) -> list[dict]:
        return sorted([c for c in cards if c.get("status") == status], key=sort_key)

    lines = [
        "# Co-helper build board",
        "",
        "> Generated from `tasks/` by `render_board.py`. Do not edit this file by hand: change a card "
        "(or use the `claim`, `set` and `log` commands), then run `python3 docs/board/render_board.py`. "
        "Run `python3 docs/board/render_board.py watch` to keep it refreshed.",
        "",
        f"**Progress:** {len(done)} of {total} cards done (P0: {len(p0_done)} of {len(p0)}). "
        f"In progress: {count['in_progress']}. In review: {count['in_review']}. Blocked: {count['blocked']}.",
        "",
        "## In progress",
        "",
        "Steps counts the card's ticked checkboxes. Last update is the newest line of the card's Log.",
        "",
    ]
    lines += table(["ID", "Title", "Owner", "Steps", "Last update"],
                   [[link(c), c["title"], c["owner"], steps_cell(c), last_update(c)] for c in of("in_progress")])
    lines += ["## In review", "", "Code and checks done; waiting for a human review and an approved commit.", ""]
    lines += table(["ID", "Title", "Owner", "Steps", "Last update"],
                   [[link(c), c["title"], c["owner"], steps_cell(c), last_update(c)] for c in of("in_review")])
    lines += ["## Blocked", "", "Read the card's Log for the reason.", ""]
    lines += table(["ID", "Title", "Owner", "Last update"],
                   [[link(c), c["title"], c["owner"], last_update(c)] for c in of("blocked")])
    lines += ["## Ready now", "",
              "Cards in `todo` whose dependencies are all `done`. "
              "Claim one with `python3 docs/board/render_board.py claim <ID> <owner>`.", ""]
    lines += table(["ID", "Title", "P", "Lane", "Suggested", "Est"],
                   [[link(c), c["title"], c["priority"], c["lane"], c.get("suggested_owner", ""), c.get("estimate", "")]
                    for c in ready])
    lines += ["## Waiting on dependencies", ""]
    lines += table(["ID", "Title", "P", "Lane", "Waiting on"],
                   [[link(c), c["title"], c["priority"], c["lane"], ", ".join(missing_deps(c, index))] for c in waiting])
    lines += ["## Backlog", "", "Later work. Move a card to `todo` when the team wants it.", ""]
    lines += table(["ID", "Title", "P", "Lane", "Depends on"],
                   [[link(c), c["title"], c["priority"], c["lane"], ", ".join(c["depends_on"]) or "none"]
                    for c in of("backlog")])
    lines += ["## Done", ""]
    lines += table(["ID", "Title", "Owner", "Lane", "Last update"],
                   [[link(c), c["title"], c["owner"], c["lane"], last_update(c)] for c in of("done")])

    lanes = sorted({c.get("lane", "") for c in cards})
    lane_rows = []
    for lane in lanes:
        group = [c for c in cards if c.get("lane") == lane]
        lane_ready = [c for c in group if c in ready]
        lane_rows.append([
            lane, str(len(lane_ready)),
            str(sum(1 for c in group if c.get("status") == "todo") - len(lane_ready)),
            str(sum(1 for c in group if c.get("status") == "in_progress")),
            str(sum(1 for c in group if c.get("status") == "in_review")),
            str(sum(1 for c in group if c.get("status") == "blocked")),
            str(sum(1 for c in group if c.get("status") == "done")),
            str(len(group)),
        ])
    lines += ["## Lanes", ""]
    lines += table(["Lane", "Ready", "Waiting", "In progress", "In review", "Blocked", "Done", "Total"], lane_rows)
    lines += ["## Problems", ""]
    lines += [f"- {p}" for p in problems] if problems else ["_None._"]
    lines.append("")
    return "\n".join(lines)


def summary_line(cards: list[dict]) -> str:
    count = {s: sum(1 for c in cards if c.get("status") == s) for s in STATUSES}
    active = sorted([c for c in cards if c.get("status") in ("in_progress", "in_review", "blocked")], key=sort_key)
    parts = [f"{c['id']}:{c['status'].replace('in_', '')}:{steps_cell(c) or '-'}" for c in active]
    return (f"done {count['done']}/{len(cards)} | ready {len(ready_cards(cards))} | "
            + (" ".join(parts) if parts else "nothing active"))


# ---------------------------------------------------------------- writing

def atomic_write(path: Path, text: str) -> None:
    fd, tmp = tempfile.mkstemp(dir=path.parent, prefix=f".{path.name}.", suffix=".tmp")
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as handle:
            handle.write(text)
        os.replace(tmp, path)
    except BaseException:
        with contextlib.suppress(FileNotFoundError):
            os.unlink(tmp)
        raise


def update_frontmatter(path: Path, updates: dict[str, str]) -> None:
    lines, body = split_card(path.read_text(encoding="utf-8"), path.name)
    done: set[str] = set()
    new_lines = []
    for raw in lines:
        key = raw.partition(":")[0].strip()
        if key in updates:
            new_lines.append(f"{key}: {updates[key]}")
            done.add(key)
        else:
            new_lines.append(raw)
    new_lines += [f"{k}: {v}" for k, v in updates.items() if k not in done]
    atomic_write(path, "---\n" + "\n".join(new_lines) + "\n---\n" + body)


def append_log(path: Path, message: str) -> None:
    text = path.read_text(encoding="utf-8").rstrip("\n")
    if "\n## Log" not in text:
        text += "\n\n## Log"
    stamp = dt.datetime.now().strftime("%Y-%m-%d %H:%M")
    atomic_write(path, f"{text}\n- {stamp} {message}\n")


@contextlib.contextmanager
def card_lock(board: Path, card_id: str):
    root = board / "tasks" / ".locks"
    root.mkdir(exist_ok=True)
    lock = root / card_id
    deadline = time.time() + 10
    while True:
        try:
            lock.mkdir()
            break
        except FileExistsError:
            with contextlib.suppress(FileNotFoundError):
                if time.time() - lock.stat().st_mtime > 60:
                    lock.rmdir()
                    continue
            if time.time() > deadline:
                raise BoardError(f"{card_id} is locked by another agent right now; try again")
            time.sleep(0.2)
    try:
        yield
    finally:
        with contextlib.suppress(FileNotFoundError):
            lock.rmdir()


def write_board(board: Path) -> list[str]:
    cards = load_cards(board)
    atomic_write(board / "BOARD.md", render(board, cards))
    return find_problems(cards)


# ---------------------------------------------------------------- commands

def cmd_render(board: Path) -> int:
    problems = write_board(board)
    cards = load_cards(board)
    print(f"wrote {board / 'BOARD.md'}: {len(cards)} cards, {len(ready_cards(cards))} ready now")
    for p in problems:
        print(f"problem: {p}")
    return 0


def cmd_status(board: Path) -> int:
    write_board(board)
    cards = load_cards(board)
    count = {s: sum(1 for c in cards if c.get("status") == s) for s in STATUSES}
    p0 = [c for c in cards if c.get("priority") == "P0"]
    print(f"Done {count['done']} of {len(cards)} (P0 {sum(1 for c in p0 if c.get('status') == 'done')} of {len(p0)})"
          f"  |  in progress {count['in_progress']}  |  in review {count['in_review']}  |  blocked {count['blocked']}")
    for heading, status in (("IN PROGRESS", "in_progress"), ("IN REVIEW", "in_review"), ("BLOCKED", "blocked")):
        group = sorted([c for c in cards if c.get("status") == status], key=sort_key)
        if not group:
            continue
        print(f"\n{heading}")
        for c in group:
            print(f"  {c['id']:<6} {c['title'][:42]:<42} {c['owner'][:20]:<20} {steps_cell(c):>5}  {last_update(c, 70)}")
    ready = sorted(ready_cards(cards), key=sort_key)
    print("\nREADY NOW   " + (", ".join(f"{c['id']} ({c['priority']})" for c in ready) or "none"))
    waiting = [c for c in cards if c.get("status") == "todo" and c not in ready]
    print(f"WAITING     {len(waiting)} cards (see BOARD.md for what each waits on)")
    print(f"BACKLOG     {count['backlog']} cards")
    done = sorted([c for c in cards if c.get("status") == "done"], key=sort_key)
    print("DONE        " + (", ".join(c["id"] for c in done) or "none"))
    return 0


def cmd_watch(board: Path, every: float, rounds: int | None) -> int:
    last = None
    n = 0
    print(f"watching {board / 'tasks'} every {every:g}s; BOARD.md stays fresh. Press Ctrl+C to stop.")
    try:
        while True:
            cards = load_cards(board)
            atomic_write(board / "BOARD.md", render(board, cards))
            line = summary_line(cards)
            if line != last:
                print(f"{dt.datetime.now().strftime('%H:%M:%S')}  {line}", flush=True)
                last = line
            n += 1
            if rounds is not None and n >= rounds:
                break
            time.sleep(every)
    except KeyboardInterrupt:
        print("stopped")
    return 0


def cmd_ready(board: Path, lane: str | None) -> int:
    cards = [c for c in ready_cards(load_cards(board)) if lane is None or c.get("lane") == lane]
    if not cards:
        print("nothing is ready" + (f" in lane {lane}" if lane else ""))
        return 0
    for c in sorted(cards, key=sort_key):
        print(f"{c['id']:<6} {c['priority']}  {c['lane']:<22} {c['title']}  ({c['_path'].relative_to(board)})")
    return 0


def cmd_claim(board: Path, card_id: str, owner: str, force: bool) -> int:
    if owner.strip().lower() in NO_OWNER:
        raise BoardError("give a real owner, for example agent:alpha or teammate-a")
    with card_lock(board, card_id):
        cards = load_cards(board)
        index = by_id(cards)
        if card_id not in index:
            raise BoardError(f"no card {card_id}")
        card = index[card_id]
        if card["status"] not in ("todo", "backlog") and not force:
            raise BoardError(f"{card_id} is {card['status']} (owner {card['owner']}); pick another card")
        waiting = missing_deps(card, index)
        if waiting and not force:
            raise BoardError(f"{card_id} is waiting on {', '.join(waiting)}; pick a card from 'ready'")
        update_frontmatter(card["_path"], {"status": "in_progress", "owner": owner})
        append_log(card["_path"], f"claimed by {owner}" + (" (forced)" if force else ""))
    write_board(board)
    print(f"claimed {card_id} for {owner}; read {card['_path'].relative_to(board)} next")
    return 0


def cmd_set(board: Path, card_id: str, status: str, note: str | None, owner: str | None) -> int:
    with card_lock(board, card_id):
        path = card_path(board, card_id)
        updates = {"status": status}
        if owner is not None:
            updates["owner"] = owner
        elif status in ("todo", "backlog"):
            updates["owner"] = "none"
        update_frontmatter(path, updates)
        append_log(path, f"status -> {status}" + (f": {note}" if note else ""))
    write_board(board)
    print(f"{card_id} is now {status}")
    return 0


def cmd_log(board: Path, card_id: str, message: str) -> int:
    with card_lock(board, card_id):
        append_log(card_path(board, card_id), message)
    write_board(board)
    print(f"logged on {card_id}")
    return 0


def cmd_check(board: Path) -> int:
    problems = find_problems(load_cards(board))
    for p in problems:
        print(f"problem: {p}")
    print("board ok" if not problems else f"{len(problems)} problem(s)")
    return 1 if problems else 0


def main(argv: list[str] | None = None) -> int:
    default_board = Path(__file__).resolve().parent
    common = argparse.ArgumentParser(add_help=False)
    common.add_argument("--board", type=Path, default=argparse.SUPPRESS,
                        help="board folder (default: the folder this script is in)")
    parser = argparse.ArgumentParser(description="Co-helper task board", parents=[common])
    sub = parser.add_subparsers(dest="cmd")
    sub.add_parser("render", parents=[common], help="write BOARD.md")
    sub.add_parser("status", parents=[common], help="print who is doing what")
    p_watch = sub.add_parser("watch", parents=[common], help="keep BOARD.md fresh and print changes")
    p_watch.add_argument("--every", type=float, default=30.0, help="seconds between refreshes (default 30)")
    p_watch.add_argument("--rounds", type=int, default=None, help=argparse.SUPPRESS)
    p_ready = sub.add_parser("ready", parents=[common], help="list cards that can start now")
    p_ready.add_argument("--lane")
    p_claim = sub.add_parser("claim", parents=[common], help="take a card")
    p_claim.add_argument("card")
    p_claim.add_argument("owner")
    p_claim.add_argument("--force", action="store_true", help="claim even if not ready")
    p_set = sub.add_parser("set", parents=[common], help="change a card's status")
    p_set.add_argument("card")
    p_set.add_argument("status", choices=STATUSES)
    p_set.add_argument("--note")
    p_set.add_argument("--owner")
    p_log = sub.add_parser("log", parents=[common], help="append to a card's Log")
    p_log.add_argument("card")
    p_log.add_argument("message")
    sub.add_parser("check", parents=[common], help="exit 1 if the board has problems")
    args = parser.parse_args(argv)
    board = Path(getattr(args, "board", default_board)).resolve()
    try:
        if args.cmd in (None, "render"):
            return cmd_render(board)
        if args.cmd == "status":
            return cmd_status(board)
        if args.cmd == "watch":
            return cmd_watch(board, args.every, args.rounds)
        if args.cmd == "ready":
            return cmd_ready(board, args.lane)
        if args.cmd == "claim":
            return cmd_claim(board, args.card, args.owner, args.force)
        if args.cmd == "set":
            return cmd_set(board, args.card, args.status, args.note, args.owner)
        if args.cmd == "log":
            return cmd_log(board, args.card, args.message)
        if args.cmd == "check":
            return cmd_check(board)
    except BoardError as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 2
    parser.print_help()
    return 2


if __name__ == "__main__":
    sys.exit(main())
