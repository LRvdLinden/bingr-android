#!/usr/bin/env python3
"""Build 200: controle op ontbrekende vertalingen. Elke L("...")-sleutel in de Kotlin-code moet in app/src/main/assets/Translations.json
staan voor alle talen (ar, de, es, fr, it, nl, pl, pt, tr, zh-Hans). Faalt (exit 1) bij ontbrekende sleutels.
Gebruik: python3 tools/check_translations.py [--list]"""
import json, re, sys, pathlib
root = pathlib.Path(__file__).resolve().parent.parent
tr = json.load(open(root / 'app/src/main/assets/Translations.json', encoding='utf-8'))
langs = ['ar', 'de', 'es', 'fr', 'it', 'nl', 'pl', 'pt', 'tr', 'zh-Hans']
rx = re.compile(r'\bL\(\s*"((?:[^"\\]|\\.)*)"')
keys = {}
for f in (root / 'app/src/main/java').rglob('*.kt'):
    for m in rx.finditer(f.read_text(encoding='utf-8')):
        k = json.loads('"' + m.group(1).replace('$', '$') + '"') if '\\' in m.group(1) else m.group(1)
        keys.setdefault(k, f.name)
bad = 0
for lg in langs:
    miss = [k for k in keys if k not in tr.get(lg, {})]
    print(f'{lg}: {len(keys) - len(miss)}/{len(keys)} aanwezig, {len(miss)} ontbreekt')
    if '--list' in sys.argv:
        for k in miss: print('   ', k)
    bad += len(miss)
sys.exit(1 if bad else 0)
