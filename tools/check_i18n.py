#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Verify i18n consistency across the 22 strings.xml files (base + 21 locale/qualifier dirs).

Hard gates (exit non-zero on any failure):
  1. Exactly the fixed 22 strings.xml files (values + 21 known locales).
  2. Every file is well-formed XML: a single <resources> root with no trailing
     garbage.
  3. No duplicate <string name="..."> tags inside any single file.
  4. Every file defines the SAME set of keys as the reference (values-ar).
  5. Every string referenced from code (R.string.*, excluding android.R.string)
     or XML (@string/* in layouts / manifest) is defined in base values.
  6. README table row counts match across README.md and all docs/README_*.md files,
     read directly from the Markdown (not generator scripts). Root README has the
     full Chinese feature table; localized files have the shared translated table.
"""
import os
import re
import sys
import glob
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
STRING_TAG_RE = re.compile(r'<string name="([^"]+)">')
JAVA_REF_RE = re.compile(r'(?<!android\.)R\.string\.([A-Za-z0-9_]+)')
XML_REF_RE = re.compile(r'@string/([A-Za-z0-9_]+)')
TABLE_SEPARATOR_RE = re.compile(r'^\|[-\s:|]+\|$')


def check_files():
    paths = sorted(glob.glob(os.path.join(RES, 'values*', 'strings.xml')))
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
    master = None
    master_name = None
    ok = True
    for p in paths:
        dirname = os.path.basename(os.path.dirname(p))
        txt = open(p, encoding='utf-8').read()
        try:
            root = ET.fromstring(txt)
        except ET.ParseError as e:
            print('ERROR: malformed XML in %s: %s' % (dirname, e))
            ok = False
            continue
        names = [el.get('name') for el in root if el.tag == 'string']
        occurrences = STRING_TAG_RE.findall(txt)
        if len(occurrences) != len(set(occurrences)):
            dups = sorted({n for n in occurrences if occurrences.count(n) > 1})
            print('ERROR: duplicate keys in %s: %s' % (dirname, dups))
            ok = False
        keys = set(names)
        if master is None:
            master = keys
            master_name = dirname
            print('reference key count: %d (%s)' % (len(keys), master_name))
            continue
        missing_keys = master - keys
        extra_keys = keys - master
        if missing_keys or extra_keys:
            ok = False
            if missing_keys:
                print('MISSING in %s: %s' % (dirname, sorted(missing_keys)))
            if extra_keys:
                print('EXTRA in %s: %s' % (dirname, sorted(extra_keys)))
    referenced = collect_referenced()
    undefined = sorted(referenced - (master or set()))
    if undefined:
        ok = False
        print('UNDEFINED referenced keys (missing from base %s): %s' % (master_name, undefined))
    else:
        print('reference coverage OK (%d referenced keys all defined)' % len(referenced))
    print('distinct keys across locales: %d' % len(master or set()))
    return ok, master or set()


def collect_referenced():
    refs = set()
    for p in glob.glob(os.path.join(SRC, '**', '*.java'), recursive=True):
        try:
            txt = open(p, encoding='utf-8', errors='ignore').read()
        except OSError:
            continue
        for m in JAVA_REF_RE.finditer(txt):
            refs.add(m.group(1))
    for p in glob.glob(os.path.join(RES, '**', '*.xml'), recursive=True):
        try:
            txt = open(p, encoding='utf-8', errors='ignore').read()
        except OSError:
            continue
        for m in XML_REF_RE.finditer(txt):
            refs.add(m.group(1))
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


def check_readme_rows():
    counts = {}
    paths = [os.path.join(ROOT, 'README.md')] + sorted(glob.glob(os.path.join(ROOT, 'docs', 'README_*.md')))
    if len(paths) != 21:
        print('ERROR: expected README.md plus 20 docs/README_*.md files, found %d' % len(paths))
        return False
    for p in paths:
        txt = open(p, encoding='utf-8').read()
        rows = read_first_table_rows(txt.splitlines())
        name = os.path.relpath(p, ROOT).replace('\\', '/')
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
    ok, _ = check_files()
    ok = check_readme_rows() and ok
    if not ok:
        sys.exit(1)
    print('i18n consistency OK')


if __name__ == '__main__':
    main()
