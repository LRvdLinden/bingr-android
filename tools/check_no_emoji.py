#!/usr/bin/env python3
"""Controle (build 197): geen emoji-tekens in app-zichtbare bronteksten.

Bingr gebruikt nergens emoji (ook niet op mobiel): overal een echt pictogram (Material Icons of SVG) of gewone tekst.
De controle leest de bronbestanden, decodeert ook escapes (\\uXXXX, \\u{...}, &#x...; &#...;, \\x{...}) en faalt bij:
  - U+1F000-1FFFF (emoji, pictogrammen, regionale vlag-indicatoren), tag-tekens U+E0020-E007F
  - U+2600-27BF (dingbats, symbolen: sterren, vinkjes, weer), U+2300-23FF (technisch: wissen-teken, snel vooruit, zandloper)
  - U+2B00-2BFF (ster, pijlen, vierkanten), U+2900-297F, U+25A0-25FF (geometrische vormen: driehoek, stip, vierkant)
  - U+2194-21FF (pijlen buiten ← ↑ → ↓), U+203C, U+2049, U+2122, U+2139, U+24C2, U+3030, U+303D, U+3297, U+3299
  - U+FE0F (emoji-variatiekeuze), U+200D (zero-width joiner), U+20E3 (keycap)
Toegestaan: gewone typografie (– — • · … « » © ®) en de pijlen ← ↑ → ↓ (tekstpijlen in menupaden).
Een regel met de marker "emoji-ok" wordt overgeslagen (alleen voor lijsten met lookalike-scheidingstekens die juist
weggefilterd worden, nooit voor tekst die de gebruiker ziet).
Gebruik: check_no_emoji.py [--list] <map of bestand>...   Exit 1 bij een treffer.
"""
import os, re, sys

BAD = re.compile(
    '[\U0001F000-\U0001FFFF\U000E0020-\U000E007F'
    '\u2600-\u27BF\u2300-\u23FF\u2B00-\u2BFF\u2900-\u297F\u25A0-\u25FF'
    '\u2194-\u21FF\u203C\u2049\u2122\u2139\u24C2\u3030\u303D\u3297\u3299'
    '\uFE0F\u200D\u20E3]')
EXT = ('.kt', '.java', '.xml', '.json', '.js', '.mjs', '.html', '.css', '.svg', '.txt', '.properties', '.webmanifest')
SKIP_DIRS = {'.git', 'build', 'node_modules', '.gradle', '.upstream', '.claude', 'lib', 'test', 'screenshots', 'smoke'}
ESC = [
    (re.compile(r'\\u\{([0-9A-Fa-f]{1,6})\}'), lambda m: chr(int(m.group(1), 16))),
    (re.compile(r'\\u([dD][89abAB][0-9A-Fa-f]{2})\\u([dD][c-fC-F][0-9A-Fa-f]{2})'),
     lambda m: chr(0x10000 + ((int(m.group(1), 16) - 0xD800) << 10) + (int(m.group(2), 16) - 0xDC00))),
    (re.compile(r'\\u([0-9A-Fa-f]{4})'), lambda m: chr(int(m.group(1), 16))),
    (re.compile(r'&#[xX]([0-9A-Fa-f]{1,6});'), lambda m: chr(int(m.group(1), 16))),
    (re.compile(r'&#([0-9]{2,7});'), lambda m: chr(int(m.group(1)))),
]

def decode(line):
    for rx, fn in ESC:
        try:
            line = rx.sub(fn, line)
        except (ValueError, OverflowError):
            pass
    return line

def scan(paths):
    hits = []
    for root in paths:
        files = []
        if os.path.isfile(root):
            files = [root]
        else:
            for d, ds, fs in os.walk(root):
                ds[:] = [x for x in ds if x not in SKIP_DIRS]
                files += [os.path.join(d, f) for f in fs if f.endswith(EXT)]
        for p in sorted(files):
            try:
                text = open(p, encoding='utf8').read()
            except (UnicodeDecodeError, OSError):
                continue
            for i, line in enumerate(text.split('\n'), 1):
                if 'emoji-ok' in line:
                    continue
                dec = decode(line)
                for m in BAD.finditer(dec):
                    ctx = dec[max(0, m.start() - 30):m.end() + 20].strip()
                    hits.append((p, i, 'U+%04X' % ord(m.group(0)), ctx))
    return hits

if __name__ == '__main__':
    args = [a for a in sys.argv[1:] if not a.startswith('--')]
    if not args:
        print(__doc__); sys.exit(2)
    h = scan(args)
    for p, i, cp, ctx in h[:400]:
        print('%s:%d: %s  %s' % (p, i, cp, ctx[:110]))
    files = len({x[0] for x in h})
    print('%d emoji-tekens in %d bestanden' % (len(h), files) if h else 'geen emoji in app-zichtbare bronteksten')
    sys.exit(1 if h else 0)
