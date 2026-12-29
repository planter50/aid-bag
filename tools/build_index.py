"""Reads the Wikipedia file and writes the title index that makes search quick.

usage: python3 tools/build_index.py wiki.zim app/src/main/assets/index.bin
"""
import collections, html, json, math, re, struct, sys, unicodedata
from libzim.reader import Archive

TOPICS = json.load(open('app/src/main/assets/app/topics.json'))['topics']
IMP = {'Top': 4, 'High': 3, 'Mid': 2, 'Low': 1}

def norm(s):
    s = ''.join(c for c in unicodedata.normalize('NFKD', s) if not unicodedata.combining(c)).lower()
    return re.sub(r'\s+', ' ', re.sub(r"['\u2019]", '', re.sub(r"[^\w\s'\u2019]|_", ' ', s))).strip()

TAG = re.compile(r'<[^>]+>')
DROP = re.compile(r'<(style|script|sup|table|figure)\b.*?</\1>|<span[^>]*display:\s*none.*?</span>', re.S)
def lead(t):
    i = t.find('data-mw-section-id="0"')
    body = t[i:i + 90000] if i >= 0 else t[:90000]
    for m in re.finditer(r'<p\b[^>]*>(.*?)</p>', DROP.sub('', body), re.S):
        s = re.sub(r'\s+', ' ', html.unescape(TAG.sub('', m[1]))).strip()
        s = re.sub(r'\s+([,.;:)])', r'\1', re.sub(r'\s*\([^()]*(\([^()]*\)[^()]*)*\)', '', s, count=1) if len(s) > 60 else s)
        if len(s) > 35:
            return s if len(s) <= 170 else s[:170].rsplit(' ', 1)[0].rstrip(',;:. ') + '...'
    return ''

def read(archive):
    arts, seen, keys = [], {}, collections.Counter()
    names = []
    for i in range(archive.all_entry_count):
        e = archive.get_entry_by_id(i)
        if e.is_redirect: continue
        it = e.get_item()
        if it.mimetype.split(';')[0] != 'text/html' or it.size < 1000 or re.match(r'(Wikipedia|Portal|Category|Template|Help|File|_)[:/_]', it.path): continue
        t = bytes(it.content).decode('utf8', 'ignore')
        m = re.search(r'"wgPageAssessments":(\{.*?\}\})', t); a = {}
        if m:
            try: a = json.loads(m[1])
            except ValueError: pass
        for k in a: keys[k] += 1
        mask = 0; best = 0
        for n, tp in enumerate(TOPICS):
            hit = [IMP.get(a[k]['importance'], 0) for k in tp['from'] if k in a]
            if hit: mask |= (max(hit) + 1) << 3 * n # 1 for 'in this topic', up to 5 for 'top importance'
        for k, v in a.items():
            if k.startswith(('Medicine', 'Pharmacology', 'Anatomy', 'First aid')): best = max(best, IMP.get(v['importance'], 0))
        if 'Disambiguation' in a: best = 0; mask = 0
        score = 0 if 'Disambiguation' in a else min(120, best * 22 + int(4 * math.log2(max(1, it.size / 20000))))
        seen[it.path] = len(arts); arts.append((it.path, e.title, lead(t), max(0, score), mask))
    for i in range(archive.all_entry_count):
        e = archive.get_entry_by_id(i)
        if not e.is_redirect: continue
        x = e; n = 0
        while x.is_redirect and n < 6: x = x.get_redirect_entry(); n += 1
        if x.path in seen: names.append((e.title.replace('_', ' '), seen[x.path]))
    for name, path in json.load(open('tools/more_names.json')).items():
        if path in seen: names.append((name, seen[path]))
        else: print('no article for the extra name', name, path)
    return arts, names, keys

def write(arts, aliases, out):
    rows = [(a[1], i) for i, a in enumerate(arts)]; have = {(norm(t), i) for t, i in rows}
    for t, i in sorted(aliases, key=lambda x: (norm(x[0]), sum(c.isupper() for c in x[0]), x[0])):
        k = (norm(t), i)
        if k[0] and k not in have: have.add(k); rows.append((t, i))
    def blob(items):
        off, buf = [0], bytearray()
        for s in items: buf += s.encode(); off.append(len(buf))
        return struct.pack(f'>{len(off)}i', *off) + struct.pack('>i', len(buf)) + bytes(buf)
    with open(out, 'wb') as f:
        f.write(struct.pack('>4i', 0x41424147, len(arts), len(rows), len(TOPICS)))
        f.write(blob([a[0] for a in arts])); f.write(blob([a[2] for a in arts]))
        f.write(bytes(a[3] for a in arts)); f.write(struct.pack(f'>{len(arts)}q', *[a[4] for a in arts]))
        f.write(blob([norm(t) for t, _ in rows])); f.write(blob([t for t, _ in rows])); f.write(struct.pack(f'>{len(rows)}i', *[i for _, i in rows]))
    return len(rows)

if __name__ == '__main__':
    archive = Archive(sys.argv[1]); arts, names, keys = read(archive); n = write(arts, names, sys.argv[2])
    print(len(arts), 'articles,', n, 'searchable names,', sum(1 for a in arts if not a[2]), 'without a summary')
    for i, t in enumerate(TOPICS): print(f"{sum(1 for a in arts if a[4] >> 3 * i & 7):6} {t['name']}")
    print('assessment keys', keys.most_common(90))
    paths = {a[0] for a in arts}
    missing = [p for g in json.load(open('app/src/main/assets/app/topics.json'))['firstaid'] for p in g['items'] if p[0] not in paths]
    if missing: sys.exit(f'First aid links without an article: {missing}')
