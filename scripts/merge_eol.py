"""Redo conflicted files of the merge in progress without regard to line endings.

usage: python scripts/merge_eol.py            (run by scripts/merge_module.sh after git merge)
A branch that rewrote a file with other line endings makes git see the whole file as one conflict. This merges
the three stages again with LF everywhere, writes the result with our side's line endings and stages it when no
real conflict is left; otherwise the file keeps only the real conflicts."""
import os
import subprocess
import tempfile

def git(*args):
    return subprocess.run(['git', *args], stdout=subprocess.PIPE, check=True).stdout

stages = {}
for line in git('ls-files', '-u', '-z').decode('utf-8').split('\0'):
    if line:
        meta, path = line.split('\t', 1)
        stages.setdefault(path, {})[meta.split()[2]] = meta.split()[1]
for path, found in stages.items():
    if not {'1', '2', '3'} <= found.keys():
        continue
    blobs = {stage: git('cat-file', 'blob', sha) for stage, sha in found.items()}
    if any(b'\0' in blob for blob in blobs.values()):
        continue
    with tempfile.TemporaryDirectory() as folder:
        names = []
        for stage, label in (('2', 'ours'), ('1', 'base'), ('3', 'theirs')):
            names.append(os.path.join(folder, label))
            with open(names[-1], 'wb') as handle:
                handle.write(blobs[stage].replace(b'\r\n', b'\n'))
        merged = subprocess.run(['git', 'merge-file', '-p', '-L', 'ours', '-L', 'base', '-L', 'theirs', *names], stdout=subprocess.PIPE)
    text = merged.stdout.replace(b'\n', b'\r\n') if b'\r\n' in blobs['2'] else merged.stdout
    with open(path, 'wb') as handle:
        handle.write(text)
    if merged.returncode == 0:
        git('add', '--', path)
    print(f'{path}: {merged.returncode} real conflict(s)')
