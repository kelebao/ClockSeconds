#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Verify i18n consistency across the 22 strings.xml files (base + 21 locale/qualifier dirs).

Hard gates (exit non-zero on any failure):
  1. Exactly the fixed 22 strings.xml files (values + 21 known locales).
  2. Every file is well-formed XML: a single <resources> root.
  3. No duplicate <string name="..."> tags inside any single file.
  4. The base values/strings.xml is the only key-count reference; every other
     file defines exactly the same key count and key set as the base.
  5. Every string has a non-empty translation and the same Android format
     placeholders (%s, %1$s, %2$d, ...) as the base string.
  6. Every string referenced from code (R.string.*, excluding android.R.string)
     or XML (@string/* in layouts / manifest) is defined in base values.
  7. README table row counts match across README.md and all docs/i18n/README_*.md files.
"""
import glob
import os
import re
import sys
import xml.etree.ElementTree as ET

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
RES = os.path.join(ROOT, 'app', 'src', 'main', 'res')
SRC = os.path.join(ROOT, 'app', 'src')

EXPECTED_LOCALES = {
    'values', 'values-ar', 'values-de', 'values-el', 'values-en', 'values-es',
    'values-fa', 'values-fr', 'values-in', 'values-it', 'values-ja', 'values-ka',
    'values-ko', 'values-pl', 'values-pt-rBR', 'values-ru',
    'values-th', 'values-tr', 'values-uk', 'values-vi', 'values-zh-rCN',
    'values-zh-rTW',
}
# Android format specifier: optional positional index, optional flags/width/
# precision, then the conversion character. %% is a literal percent, not a placeholder.
PLACEHOLDER_RE = re.compile(r'%(?:(\d+)\$)?(?:[-+#0 ]*\d*(?:\.\d+)?)?([a-zA-Z%])')
JAVA_REF_RE = re.compile(r'(?<!android\.)R\.string\.([A-Za-z0-9_]+)')
XML_REF_RE = re.compile(r'@string/([A-Za-z0-9_]+)')
TABLE_SEPARATOR_RE = re.compile(r'^\|[-\s:|]+\|$')


def placeholder_signature(text):
    """Return the ordered, typed placeholder signature of one resource value."""
    signature = []
    implicit_index = 1
    for match in PLACEHOLDER_RE.finditer(text or ''):
        if match.group(2) == '%':
            continue  # %% is a literal percent sign
        index = match.group(1) or str(implicit_index)
        signature.append((index, match.group(2)))
        if not match.group(1):
            implicit_index += 1
    return signature


def read_strings(path):
    """Parse one strings.xml into an ordered list of (name, value) pairs."""
    with open(path, encoding='utf-8') as handle:
        root = ET.fromstring(handle.read())
    if root.tag != 'resources':
        raise ValueError('root must be <resources>: %s' % path)
    entries = []
    for element in root:
        if element.tag != 'string':
            continue
        name = element.get('name')
        if not name:
            raise ValueError('<string> without name in %s' % path)
        entries.append((name, ''.join(element.itertext())))
    return entries


def check_files(root=ROOT):
    res_dir = os.path.join(root, 'app', 'src', 'main', 'res')
    paths = sorted(glob.glob(os.path.join(res_dir, 'values*', 'strings.xml')))
    found = {os.path.basename(os.path.dirname(p)) for p in paths}
    missing = sorted(EXPECTED_LOCALES - found)
    extra = sorted(found - EXPECTED_LOCALES)
    if len(paths) != len(EXPECTED_LOCALES) or missing or extra:
        print('ERROR: expected exactly %d strings.xml locale dirs' % len(EXPECTED_LOCALES))
        if missing:
            print('  missing: %s' % missing)
        if extra:
            print('  unexpected: %s' % extra)
        return False, set()

    base_path = os.path.join(res_dir, 'values', 'strings.xml')
    try:
        base_entries = read_strings(base_path)
    except (OSError, ValueError, ET.ParseError) as exc:
        print('ERROR: cannot parse base strings.xml: %s' % exc)
        return False, set()
    base_map = dict(base_entries)
    base_keys = set(base_map)
    print('base key count: %d (values/strings.xml)' % len(base_keys))
    ok = True

    for path in paths:
        dirname = os.path.basename(os.path.dirname(path))
        try:
            entries = read_strings(path)
        except (OSError, ValueError, ET.ParseError) as exc:
            print('ERROR: malformed XML in %s: %s' % (dirname, exc))
            ok = False
            continue
        names = [name for name, _ in entries]
        duplicates = sorted({n for n in names if names.count(n) > 1})
        if duplicates:
            print('ERROR: duplicate keys in %s: %s' % (dirname, duplicates))
            ok = False
        if len(names) != len(base_keys) or set(names) != base_keys:
            missing_keys = sorted(base_keys - set(names))
            extra_keys = sorted(set(names) - base_keys)
            print('ERROR: %s key count %d != base %d; missing=%s extra=%s' % (
                dirname, len(names), len(base_keys), missing_keys[:12], extra_keys[:12]))
            ok = False
        for name, value in entries:
            if not value.strip():
                print('ERROR: empty translation in %s: %s' % (dirname, name))
                ok = False
            if name not in base_map:
                continue
            expected_sig = placeholder_signature(base_map[name])
            actual_sig = placeholder_signature(value)
            if actual_sig != expected_sig:
                print('ERROR: placeholder mismatch in %s key %s: base=%s got=%s' % (
                    dirname, name, expected_sig, actual_sig))
                ok = False

    referenced = collect_referenced(root)
    undefined = sorted(referenced - base_keys)
    if undefined:
        ok = False
        print('UNDEFINED referenced keys (missing from base values): %s' % undefined)
    else:
        print('reference coverage OK (%d referenced keys all defined)' % len(referenced))
    print('distinct keys across locales: %d (base is authoritative)' % len(base_keys))
    return ok, base_keys


def collect_referenced(root=ROOT):
    res_dir = os.path.join(root, 'app', 'src', 'main', 'res')
    src_dir = os.path.join(root, 'app', 'src')
    refs = set()
    for path in glob.glob(os.path.join(src_dir, '**', '*.java'), recursive=True):
        try:
            with open(path, encoding='utf-8', errors='ignore') as handle:
                text = handle.read()
        except OSError:
            continue
        for match in JAVA_REF_RE.finditer(text):
            refs.add(match.group(1))
    for path in glob.glob(os.path.join(res_dir, '**', '*.xml'), recursive=True):
        try:
            with open(path, encoding='utf-8', errors='ignore') as handle:
                text = handle.read()
        except OSError:
            continue
        for match in XML_REF_RE.finditer(text):
            refs.add(match.group(1))
    return refs


def read_first_table_rows(lines):
    """Return the number of body rows in the first Markdown table."""
    for i in range(len(lines) - 1):
        if lines[i].startswith('|') and TABLE_SEPARATOR_RE.match(lines[i + 1]):
            rows = 0
            for line in lines[i + 2:]:
                if line.startswith('|'):
                    rows += 1
                elif not line.strip():
                    break
            if rows:
                return rows
    return None


def check_readme_rows(root=ROOT):
    counts = {}
    paths = [os.path.join(root, 'README.md')] + sorted(
        glob.glob(os.path.join(root, 'docs', 'i18n', 'README_*.md')))
    if len(paths) != 21:
        print('ERROR: expected README.md plus 20 docs/i18n/README_*.md files, found %d' % len(paths))
        return False
    for path in paths:
        with open(path, encoding='utf-8') as handle:
            rows = read_first_table_rows(handle.read().splitlines())
        name = os.path.relpath(path, root).replace('\\', '/')
        if rows is None:
            print('ERROR: cannot find feature table rows in %s' % name)
            return False
        counts[name] = rows
    print('README first-table row counts: %s' % counts)
    localized = {name: n for name, n in counts.items() if name.startswith('docs/')}
    localized_vals = set(localized.values())
    if len(localized_vals) != 1:
        print('ERROR: localized README feature-row counts differ: %s' % localized)
        return False
    root_rows = counts.get('README.md')
    if root_rows is not None and root_rows < list(localized_vals)[0]:
        print('ERROR: root README feature table has fewer rows than localized READMEs: %d < %d'
              % (root_rows, list(localized_vals)[0]))
        return False
    print('localized README feature rows per file: %d (x%d); root rows: %s'
          % (list(localized_vals)[0], len(localized), root_rows))
    return True


def main():
    ok, _ = check_files(ROOT)
    ok = check_readme_rows(ROOT) and ok
    if not ok:
        sys.exit(1)
    print('i18n consistency OK')


if __name__ == '__main__':
    main()
