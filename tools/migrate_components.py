#!/usr/bin/env python3
"""One-off migration: stock Material components -> Rhylotic's own (DESIGN.md §6)."""
import re
import subprocess
import sys

RENAMES = [
    # (material name, rhylotic name, named args to drop)
    ("LargeTopAppBar", "RhyLargeTopBar", ["colors", "expandedHeight", "collapsedHeight"]),
    ("TopAppBar", "RhyTopBar", ["colors", "expandedHeight"]),
    ("AlertDialog", "RhyAlertDialog", ["containerColor", "shape", "properties"]),
    ("ModalBottomSheet", "RhySheet", ["containerColor", "dragHandle", "windowInsets"]),
    ("Scaffold", "RhyScaffold", ["containerColor", "contentColor"]),
    ("OutlinedTextField", "RhyTextField", ["colors", "shape"]),
    ("TextField", "RhyTextField", ["colors", "shape"]),
    ("FilterChip", "RhyChip", ["colors", "border", "shape", "elevation"]),
    ("InputChip", "RhyChip", ["colors", "border", "shape", "elevation"]),
    ("AssistChip", "RhyActionChip", ["colors", "border", "shape", "elevation"]),
    ("SuggestionChip", "RhyActionChip", ["colors", "border", "shape", "elevation", "icon"]),
    ("Checkbox", "RhyCheckbox", ["colors"]),
    ("Switch", "RhySwitch", ["colors", "thumbContent"]),
    ("RadioButton", "RhyRadio", ["colors"]),
    ("OutlinedButton", "RhySecondaryButton", ["colors", "contentPadding", "border", "shape"]),
    ("FilledTonalButton", "RhySecondaryButton", ["colors", "contentPadding", "shape"]),
    ("ElevatedButton", "RhySecondaryButton", ["colors", "contentPadding", "shape"]),
    ("TextButton", "RhyTextButton", ["contentPadding", "shape"]),
    ("Button", "RhyButton", ["contentPadding", "shape"]),
    ("DropdownMenu", "RhyDropdownMenu", ["containerColor", "shape", "tonalElevation", "shadowElevation"]),
    ("SnackbarHost", "RhySnackbarHost", []),
    ("HorizontalDivider", "RhyRule", ["thickness", "color"]),
]


def call_end(s, i):
    """i points just after '('; return index of the matching ')'."""
    depth, j, n = 1, i, len(s)
    while j < n:
        c = s[j]
        if s.startswith("//", j):
            j = s.index("\n", j)
            continue
        if s.startswith("/*", j):
            j = s.index("*/", j) + 2
            continue
        if c == '"':
            if s.startswith('"""', j):
                j = s.index('"""', j + 3) + 3
                continue
            j += 1
            while s[j] != '"':
                if s[j] == '\\':
                    j += 1
                elif s[j] == '$' and s[j + 1] == '{':
                    k, d = j + 2, 1
                    while d:
                        d += {'{': 1, '}': -1}.get(s[k], 0)
                        k += 1
                    j = k - 1
                j += 1
        elif c == "'":
            j = s.index("'", j + 3 if s[j + 1] == '\\' else j + 2)
        elif c in '([{':
            depth += 1
        elif c in ')]}':
            depth -= 1
            if depth == 0:
                return j
        j += 1
    raise ValueError("unbalanced")


def split_args(body):
    """Split top-level comma-separated args, returning (start, end) spans."""
    spans, depth, start, j = [], 0, 0, 0
    n = len(body)
    while j < n:
        c = body[j]
        if body.startswith("//", j):
            j = body.find("\n", j)
            if j < 0: j = n
            continue
        if c == "'":
            j = body.index("'", j + 3 if body[j + 1] == '\\' else j + 2) + 1
            continue
        if c == '"':
            k = call_end(body + ')', j) if False else None
            # skip string
            j += 1
            while j < n and body[j] != '"':
                if body[j] == '\\':
                    j += 1
                elif body[j] == '$' and j + 1 < n and body[j + 1] == '{':
                    d, j = 1, j + 2
                    while d:
                        d += {'{': 1, '}': -1}.get(body[j], 0)
                        j += 1
                    j -= 1
                j += 1
        elif c in '([{':
            depth += 1
        elif c in ')]}':
            depth -= 1
        elif c == ',' and depth == 0:
            spans.append((start, j))
            start = j + 1
        j += 1
    if body[start:].strip():
        spans.append((start, n))
    return spans


def drop_args(body, names):
    if not names:
        return body
    spans = split_args(body)
    keep = []
    for a, b in spans:
        seg = body[a:b]
        m = re.match(r'\s*(\w+)\s*=(?!=)', seg)
        if m and m.group(1) in names:
            continue
        keep.append(seg)
    out = ",".join(keep)
    if body.rstrip().endswith(",") and not out.rstrip().endswith(","):
        out = out.rstrip() + ",\n" if "\n" in body else out
    return out


def migrate(s):
    used = set()
    for old, new, drops in RENAMES:
        pat = re.compile(r'(?<![\w])(?:androidx\.compose\.material3\.)?' + old + r'\(')
        pos = 0
        while True:
            m = pat.search(s, pos)
            if not m:
                break
            # skip definitions like "fun Button(" and qualified names like "Foo.Button("
            pre = s[max(0, m.start() - 4):m.start()]
            if pre.endswith("fun ") or (m.start() > 0 and s[m.start() - 1] == '.' and not s[m.start():].startswith("androidx")):
                pos = m.end()
                continue
            open_i = m.end()
            close_i = call_end(s, open_i)
            body = drop_args(s[open_i:close_i], drops)
            s = s[:m.start()] + new + "(" + body + s[close_i:]
            used.add(new)
            pos = m.start() + len(new) + 1
    return s, used


def fix_imports(s, used):
    names = [old for old, _, _ in RENAMES]
    for old in names:
        s = re.sub(r'^import androidx\.compose\.material3\.' + old + r'\n', '', s, flags=re.M)
    s = re.sub(r'^import androidx\.compose\.material3\.(FilterChipDefaults|AssistChipDefaults|InputChipDefaults|TopAppBarDefaults|ButtonDefaults|CheckboxDefaults|SwitchDefaults)\n', '', s, flags=re.M)
    s = re.sub(r'^import com\.daffyderp\.rhylotic\.core\.designsystem\.rhyFilterChipColors\n', '', s, flags=re.M)
    need = [n for n in sorted(used) if not re.search(r'^import com\.daffyderp\.rhylotic\.core\.designsystem\.' + n + r'$', s, re.M)]
    if need and "package com.daffyderp.rhylotic.core.designsystem\n" not in s:
        imports = "".join(f"import com.daffyderp.rhylotic.core.designsystem.{n}\n" for n in need)
        s = re.sub(r'^(package [^\n]+\n\n)', lambda m: m.group(1) + imports, s, count=1, flags=re.M)
    return s


if __name__ == "__main__":
    files = subprocess.check_output(["git", "ls-files", "*.kt"], text=True).split()
    files = [f for f in files if "/core/designsystem/" not in f and ("/src/main/" in f)]
    changed = 0
    for f in files:
        src = open(f).read()
        try:
            out, used = migrate(src)
        except Exception as e:
            print("FAILED", f, e, file=sys.stderr)
            continue
        out = re.sub(r',?\s*colors\s*=\s*rhyFilterChipColors\(\)', '', out)
        if out != src:
            out = fix_imports(out, used)
            open(f, "w").write(out)
            changed += 1
            print(f, sorted(used))
    print(changed, "files", file=sys.stderr)
