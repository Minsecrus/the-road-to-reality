"""Turns the log and the manifest of a client-check run into run/client-check/report.md (docs/032).

Every WARN / ERROR / FATAL line of logs/latest.log is sorted into one of: model, blockstate, texture and atlas,
shader, exception (with its stack trace), other. Lines that differ only in a resource name are grouped.
The manifest written by the client (client-check-manifest.json) supplies the list of screenshots and what the
running client itself found: missing models, missing sprites, raw translation keys in names and tooltips.

Exit status: 0 when the client finished its script and the launcher reported no violation, 1 otherwise.
Findings in the log do not change the exit status; they are what the report is for.
"""
import argparse
import json
import re
import sys
from collections import OrderedDict, defaultdict
from pathlib import Path

REPO = Path(__file__).resolve().parents[1]
GAME = REPO / 'run/client-check'
LEVEL = re.compile(r'^\[[^\]]*\] \[([^\]/]*)/(WARN|ERROR|FATAL)\] \[([^\]]*)\]: (.*)$')
START = re.compile(r'^\[[^\]]*\] \[[^\]]*/(?:INFO|DEBUG|TRACE|WARN|ERROR|FATAL)\]')
CATEGORIES = [
    ('shader', re.compile(r'shader|program .*(link|compil)|glsl|uniform', re.I)),
    ('blockstate', re.compile(r'blockstate|block state|variant|multipart', re.I)),
    ('texture / atlas', re.compile(r'textur|atlas|sprite|mcmeta|\.png|mipmap', re.I)),
    ('model', re.compile(r'model', re.I)),
]
RESOURCE = re.compile(r"[a-z0-9_.-]+:[a-z0-9_./-]+(#[a-z0-9_=,]*)?")


def read_log(path):
    """Yields (thread, level, logger, message, continuation lines)."""
    current = None
    for raw in path.read_text(encoding='utf-8', errors='replace').splitlines():
        match = LEVEL.match(raw)
        if match:
            if current:
                yield current
            current = [match.group(1), match.group(2), match.group(3), match.group(4), []]
        elif START.match(raw):
            if current:
                yield current
            current = None
        elif current is not None:
            current[4].append(raw)
    if current:
        yield current


def categorise(message, extra):
    text = message + '\n' + '\n'.join(extra)
    if re.search(r'Exception|\bError\b.*:|^\s+at |Caused by', text, re.M) and any(line.lstrip().startswith('at ') for line in extra):
        return 'exception'
    for name, pattern in CATEGORIES:
        if pattern.search(message):
            return name
    if re.search(r'Exception', message):
        return 'exception'
    return 'other'


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('--game-dir', type=Path, default=GAME)
    parser.add_argument('--launcher-exit', type=int, default=None)
    args = parser.parse_args()
    game = args.game_dir
    out = []
    ok = True

    manifest = {}
    manifest_path = game / 'client-check-manifest.json'
    if manifest_path.exists():
        manifest = json.loads(manifest_path.read_text(encoding='utf-8'))
    else:
        ok = False
    launcher = {}
    launcher_path = game / 'launcher.json'
    if launcher_path.exists():
        try:
            launcher = json.loads(launcher_path.read_text(encoding='utf-8-sig'))
        except ValueError:
            launcher = {}
    shots_dir = game / 'screenshots'
    files = sorted(file.name for file in shots_dir.glob('*.png')) if shots_dir.exists() else []
    status = manifest.get('status', 'the client wrote no manifest (it did not reach the end of its script)')
    if status != 'ok' or launcher.get('Violation') or launcher.get('TimedOut') or args.launcher_exit not in (None, 0):
        ok = False

    out.append('# Client check report')
    out.append('')
    out.append(f'- result: **{"PASSED" if ok else "FAILED"}**')
    out.append(f'- client script status: {status}')
    if args.launcher_exit is not None:
        out.append(f'- launcher exit code: {args.launcher_exit}')
    if launcher:
        out.append(f'- hidden desktop: `{launcher.get("Desktop")}`; launcher desktop `{launcher.get("LauncherDesktop")}`; '
                   f'watchdog checks: {launcher.get("WatchdogChecks")}; violation: {launcher.get("Violation") or "none"}; '
                   f'timed out: {launcher.get("TimedOut")}; seconds: {launcher.get("Seconds")}')
        out.append(f'- cursor clip rectangle before `{launcher.get("ClipBefore")}`, after `{launcher.get("ClipAfter")}`, '
                   f'virtual screen `{launcher.get("VirtualScreen")}`; processes left: {launcher.get("ProcessesLeft")}')
    if manifest:
        out.append(f'- window {manifest.get("window")}, language {manifest.get("language")}, {manifest.get("ticks")} ticks, '
                   f'{manifest.get("frames")} frames; cursor-mode resets inside the client: {manifest.get("cursor_resets")}')
        out.append(f'- content: {manifest.get("blocks")} blocks in {manifest.get("block_appearances")} distinct appearances, '
                   f'{manifest.get("items")} items')
    out.append(f'- screenshots on disk: {len(files)}')
    out.append('')

    out.append('## Found by the running client')
    out.append('')
    problems = manifest.get('problems', [])
    if not problems:
        out.append('No missing block or item model, no raw translation key in an item name or tooltip, no tooltip or '
                   'placement error.')
    else:
        grouped = defaultdict(list)
        for entry in problems:
            grouped[entry['kind']].append(entry)
        for kind, entries in sorted(grouped.items()):
            out.append(f'### {kind} ({len(entries)})')
            out.append('')
            for entry in entries:
                out.append(f'- `{entry["subject"]}`: {entry["detail"]}')
            out.append('')
    out.append('')
    grouped = defaultdict(list)
    for entry in manifest.get('notes', []):
        grouped[entry['kind']].append(entry)
    for kind, entries in sorted(grouped.items()):
        out.append(f'### note: {kind} ({len(entries)})')
        out.append('')
        if kind.endswith('_with_missing_texture'):
            out.append('Rendered with the black-and-magenta placeholder (texture not painted yet):')
            out.append('')
            out.append(', '.join(f'`{entry["subject"]}`' for entry in entries))
        else:
            for entry in entries:
                out.append(f'- `{entry["subject"]}`: {entry["detail"]}')
        out.append('')

    out.append('## Log: warnings, errors, exceptions')
    out.append('')
    log = game / 'logs/latest.log'
    if not log.exists():
        out.append('`logs/latest.log` does not exist.')
        ok = False
    else:
        buckets = defaultdict(OrderedDict)
        total = 0
        for thread, level, logger, message, extra in read_log(log):
            total += 1
            category = categorise(message, extra)
            key = (level, logger, RESOURCE.sub('<id>', message) if category != 'exception' else message)
            bucket = buckets[category].setdefault(key, {'count': 0, 'examples': [], 'extra': extra})
            bucket['count'] += 1
            if len(bucket['examples']) < 400:
                bucket['examples'].append(message)
        out.append(f'{total} WARN/ERROR/FATAL entries in `logs/latest.log`.')
        out.append('')
        for category in ['model', 'blockstate', 'texture / atlas', 'shader', 'exception', 'other']:
            entries = buckets.get(category, {})
            out.append(f'### {category} ({sum(entry["count"] for entry in entries.values())})')
            out.append('')
            if not entries:
                out.append('none')
                out.append('')
                continue
            for (level, logger, pattern), entry in entries.items():
                if entry['count'] == 1:
                    out.append(f'- {level} `{logger}`: {entry["examples"][0]}')
                else:
                    out.append(f'- {level} `{logger}` x{entry["count"]}: {pattern}')
                    names = []
                    for example in entry['examples']:
                        names.extend(match.group(0) for match in RESOURCE.finditer(example))
                    names = sorted(set(names))
                    if names:
                        out.append('  - ' + ', '.join(f'`{name}`' for name in names[:400]))
                if category == 'exception' or any(line.lstrip().startswith(('at ', 'Caused by')) for line in entry['extra']):
                    out.append('')
                    out.append('  ```')
                    for line in entry['extra'][:25]:
                        out.append('  ' + line.rstrip())
                    if len(entry['extra']) > 25:
                        out.append(f'  ... {len(entry["extra"]) - 25} more lines')
                    out.append('  ```')
            out.append('')

    out.append('## Screenshots')
    out.append('')
    listed = {entry['file']: entry for entry in manifest.get('screenshots', [])}
    for name in files:
        entry = listed.get(name, {})
        out.append(f'### {name}')
        out.append('')
        entries = entry.get('entries', [])
        if entry.get('kind') == 'blocks':
            out.append('Left to right, back row first: ' + ', '.join(f'`{value}`' for value in entries))
        elif entry.get('kind') == 'items':
            out.append('Row by row: ' + ', '.join(f'`{value}`' for value in entries))
        else:
            out.append('; '.join(entries))
        out.append('')
    for name in sorted(set(listed) - set(files)):
        out.append(f'- MISSING on disk: {name}')
        ok = False

    target = game / 'report.md'
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text('\n'.join(out) + '\n', encoding='utf-8')
    print(f'{"PASSED" if ok else "FAILED"}: {len(files)} screenshot(s); report at {target}')
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
