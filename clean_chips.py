#!/usr/bin/env python3
"""Clean chip data: dedupe mangled/garbage, normalize, fix Micron storage,
add Micron JZ FBGA marking codes (source: MIC Solutions Micron brand list,
https://www.micsolutions.app/ic/brand/micron/ , checked 2026-12-28).
JZ = short FBGA code printed on Micron packages, not a separate company.
Extra verified: JZ015, JZ097 (MIC decoder-evidence pages), JZ220 (SMDMark)."""
import json, re, collections, os

ROOT = os.path.expanduser('~/workspace/memory-ram-apk')
chips = json.load(open(f'{ROOT}/data/chips.json'))
before = len(chips)

# --- remove garbage rows (code is a description, not a part number) and
# mangled duplicates of codes already present in correct form ---
REMOVE = {
 '128Gb',            # description, mfr '-'
 'MMC5.1',           # description, mfr '64Gb'
 'Micron Technology',# description as code
 'SK Hynix',         # description as code (code field = 'SK Hynix eMMC 5.1' mfr field)
 'KM8F800JA-B813',   # missing '1': duplicate of KM8F8001JA-B813
 'KM8F800JM-B813',   # missing '1': duplicate of KM8F8001JM-B813
 'KM8F800MM-B813',   # missing '1': duplicate of KM8F8001MM-B813
 'KMDV6001DM(DA)-B620',  # parenthesised variant of KMDV6001DM-B620 / DA
 'H9QT1GGBN6*129',   # contains '*', mangled/truncated
}
removed = []
out = []
for c in chips:
    code = c['code'].strip()
    if code in REMOVE or c['mfr'] in ('-','64Gb','MMC5.1','eMMC 5.1'):
        removed.append(code); continue
    c = dict(c); c['code'] = code
    # fix missing dash before suffix in user-table SK hynix codes
    c['code'] = re.sub(r'(DAR)(KMM|KEM)$', r'\1-\2', c['code'])
    c['code'] = c['code'].replace('MTFC4GLWDM-4M AAT A', 'MTFC4GLWDM-4M AAT')
    # manufacturer normalize
    m = c['mfr'].strip()
    if m.lower().startswith('sk'): m = 'SK hynix'
    elif m.startswith('Micron'): m = 'Micron'
    c['mfr'] = m
    # type normalize: MCP -> eMCP (eMMC) / uMCP (UFS)
    tech = (c.get('tech') or '').strip()
    if c['type'] == 'MCP':
        c['type'] = 'uMCP' if tech.upper().startswith('UFS') else 'eMCP'
    # tech normalize
    t = tech.replace('MMC5.1','eMMC 5.1').replace('eMMC5.1','eMMC 5.1')
    t = re.sub(r'^UFS(\d)', r'UFS \1', t)
    t = t.replace(' HS400','').replace(' G3 2Lane','').replace(' G4 2Lane','')
    if t in ('NO','eMMC','3.3V Mass Production','-40C to +105C','256GB 1.8V','8GB 3.3V / 1.8V'):
        t = ''
    c['tech'] = t
    # storage fix: parse from Micron MTFC code / Samsung KLUxG code when null
    if c.get('storage') is None:
        mm = re.match(r'MTFC(\d+)(G|T)', c['code'])
        if mm:
            v = int(mm.group(1)); c['storage'] = v*1024 if mm.group(2)=='T' else v
        elif c['code'].startswith('KLUGG'):
            c['storage'] = 1024  # Samsung UFS 1TB tier (KLUB=32..KLUFG=512,KLUGG=1024)
    out.append(c)

# exact-code dedupe after normalization (keep first, prefer verified/user-table)
seen = {}
deduped = []
for c in sorted(out, key=lambda x: (0 if x.get('verified') else 1)):
    if c['code'] in seen:
        deduped.append(c['code']); continue
    seen[c['code']] = c
out = list(seen.values())

# --- Micron JZ FBGA marking codes: (code, storageGB, ramGB or None, type) ---
JZ = """JZ001 16 1.5 eMCP
JZ002 8 1 eMCP
JZ003 32 2 eMCP
JZ004 32 3 eMCP
JZ005 16 1 eMCP
JZ006 16 3 eMCP
JZ007 32 2 eMCP
JZ008 16 2 eMCP
JZ009 16 - eMMC
JZ010 32 - eMMC
JZ011 16 3 eMCP
JZ012 32 2 eMCP
JZ013 32 3 eMCP
JZ014 32 2 eMCP
JZ015 32 3 eMCP
JZ016 32 - eMMC
JZ017 32 - eMMC
JZ018 32 3 eMCP
JZ019 32 - eMMC
JZ021 16 - eMMC
JZ022 16 - eMMC
JZ023 64 - eMMC
JZ024 16 2 eMCP
JZ025 32 2 eMCP
JZ027 32 3 eMCP
JZ029 32 3 eMCP
JZ030 32 3 eMCP
JZ031 32 3 eMCP
JZ032 16 2 eMCP
JZ033 16 2 eMCP
JZ034 32 3 eMCP
JZ035 32 3 eMCP
JZ036 32 - eMMC
JZ037 64 - eMMC
JZ038 32 - eMMC
JZ040 64 6 eMCP
JZ041 16 - eMMC
JZ042 32 - eMMC
JZ043 64 - eMMC
JZ045 32 3 eMCP
JZ046 16 2 eMCP
JZ047 64 2 eMCP
JZ048 64 4 eMCP
JZ049 64 4 eMCP
JZ050 32 3 eMCP
JZ051 32 3 eMCP
JZ052 64 6 eMCP
JZ053 64 4 eMCP
JZ054 64 6 eMCP
JZ055 64 4 eMCP
JZ056 128 - eMMC
JZ057 128 - eMMC
JZ059 256 - eMMC
JZ060 64 - eMMC
JZ061 256 - eMMC
JZ062 64 - eMMC
JZ064 128 - eMMC
JZ065 128 - eMMC
JZ066 64 4 eMCP
JZ067 256 - eMMC
JZ068 256 - eMMC
JZ069 64 6 eMCP
JZ075 64 - eMMC
JZ077 16 - eMMC
JZ083 32 3 eMCP
JZ084 128 - eMMC
JZ085 128 - eMMC
JZ086 64 - eMMC
JZ087 32 - eMMC
JZ088 16 - eMMC
JZ089 16 1 eMCP
JZ090 64 3 eMCP
JZ091 32 3 eMCP
JZ092 32 - eMMC
JZ094 16 2 eMCP
JZ095 64 3 eMCP
JZ097 128 4 eMCP
JZ099 8 1 eMCP
JZ100 128 6 uMCP
JZ101 64 - eMMC
JZ103 128 4 uMCP
JZ104 128 4 uMCP
JZ105 128 6 uMCP
JZ108 64 4 eMCP
JZ109 64 3 eMCP
JZ110 2 - eMCP
JZ114 128 6 uMCP
JZ117 8 - eMMC
JZ125 64 4 eMCP
JZ126 64 4 eMCP
JZ128 64 4 eMCP
JZ130 128 - eMMC
JZ133 16 - eMMC
JZ141 8 2 eMCP
JZ144 128 - UFS
JZ146 256 - UFS
JZ149 512 - UFS
JZ150 128 4 uMCP
JZ151 128 6 uMCP
JZ152 128 8 uMCP
JZ153 128 4 uMCP
JZ154 128 6 uMCP
JZ155 128 8 uMCP
JZ156 128 - eMMC
JZ159 128 - eMMC
JZ160 64 - eMMC
JZ164 128 - UFS
JZ165 64 - UFS
JZ167 64 - eMMC
JZ168 64 6 uMCP
JZ169 64 6 uMCP
JZ170 128 - eMMC
JZ171 256 8 uMCP
JZ177 64 4 uMCP
JZ178 64 - UFS
JZ179 64 - eMMC
JZ180 128 - eMMC
JZ183 128 6 uMCP
JZ185 64 3 eMCP
JZ186 64 4 eMCP
JZ187 128 4 eMCP
JZ188 128 6 eMCP
JZ189 128 - UFS
JZ195 256 8 eMCP
JZ196 64 - UFS
JZ199 256 6 uMCP
JZ220 256 - eMMC
JZ242 256 - UFS
JZ255 64 4 uMCP
JZ256 64 4 uMCP
JZ266 128 8 eMCP
JZ276 64 4 uMCP
JZ277 256 6 uMCP
JZ302 128 8 eMCP
JZ303 256 12 uMCP
JZ327 128 8 uMCP
JZ336 128 8 uMCP
JZ341 128 - UFS
JZ345 128 - eMMC
JZ347 512 - UFS
JZ348 256 - UFS
JZ350 512 - UFS
JZ360 128 8 uMCP
JZ361 256 8 uMCP
JZ362 512 8 uMCP
JZ369 256 - UFS
JZ380 128 - UFS
JZ383 128 8 uMCP
JZ385 128 4 uMCP
JZ386 128 6 uMCP
JZ387 128 8 uMCP
JZ395 256 6 uMCP
JZ396 256 8 uMCP
JZ401 128 6 uMCP
JZ402 256 6 uMCP
JZ405 512 8 uMCP
JZ412 512 12 uMCP
JZ417 128 - UFS
JZ418 256 - UFS
JZ420 128 - eMMC
JZ435 128 6 uMCP
JZ441 64 6 uMCP
JZ442 64 4 uMCP
JZ447 128 - UFS
JZ459 512 - UFS
JZ466 128 8 uMCP
JZ467 256 8 uMCP
JZ478 64 3 eMCP
JZ479 128 4 eMCP
JZ481 64 4 eMCP
JZ487 256 16 uMCP
JZ495 64 - eMMC
JZ496 128 - eMMC
JZ497 512 12 uMCP
JZ512 256 8 uMCP
JZ520 512 12 uMCP
JZ521 256 12 uMCP
JZ528 64 - UFS
JZ540 256 - UFS
JZ552 512 - uMCP
JZ553 512 16 eMCP
JZ566 256 - UFS
JZ569 256 12 uMCP
JZ575 256 8 uMCP
JZ586 256 12 uMCP
JZ588 512 - UFS
JZ590 512 - UFS
JZ595 256 - UFS
JZ622 512 16 uMCP
JZ636 512 - UFS
JZ637 128 8 eMCP
JZ678 256 8 uMCP
JZ686 8 - eMCP
JZ732 128 4 eMCP
JZ899 4 - eMCP
JZ977 16 2 eMCP"""
# balls/dram only where cross-checked in search results 2026-12-28
JZ_EXTRA = {  # code: (balls, dram, tech)
 'JZ003': (221,'LPDDR3','eMMC 5.1'), 'JZ024': (221,'LPDDR3','eMMC 5.1'),
 'JZ103': (254,'LPDDR4X','UFS'), 'JZ127': (221,'LPDDR3','eMMC 5.1'),
 'JZ159': (153,'','eMMC'), 'JZ479': (254,'LPDDR4X','eMMC 5.1'),
 'JZ495': (153,'','eMMC 5.1'),
}
jz_added = 0
for line in JZ.strip().splitlines():
    code, st, ram, typ = line.split()
    if code in seen: continue
    balls, dram, tech = JZ_EXTRA.get(code, (None,'',''))
    if not tech:
        tech = {'eMCP':'eMMC','uMCP':'UFS','eMMC':'eMMC','UFS':'UFS'}[typ]
    c = dict(id=0, code=code, type=typ, storage=float(st),
             ram=None if ram=='-' else float(ram), tech=tech, dram=dram,
             balls=balls, mfr='Micron', source='mic-jz', verified=False)
    out.append(c); seen[code]=c; jz_added += 1

# JZ127 was in cross-check but not brand list transcription above? add if missing
if 'JZ127' not in seen:
    out.append(dict(id=0,code='JZ127',type='eMCP',storage=64,ram=4,tech='eMMC 5.1',
                    dram='LPDDR3',balls=221,mfr='Micron',source='mic-jz',verified=False))
    jz_added += 1

def num(v):
    if v is None: return None
    return int(v) if float(v)==int(v) else v
for c in out:
    c['storage']=num(c.get('storage')); c['ram']=num(c.get('ram'))
    c.setdefault('dram',''); c.setdefault('tech',''); c.setdefault('balls',None)

# sort: mfr, type order, storage, ram, code
torder={'eMCP':0,'uMCP':1,'eMMC':2,'UFS':3}
out.sort(key=lambda c:(c['mfr'], torder.get(c['type'],9), c['storage'] or 0, c['ram'] or 0, c['code']))
for i,c in enumerate(out,1): c['id']=i

json.dump(out, open(f'{ROOT}/data/chips.json','w'), ensure_ascii=False, indent=1)
data=json.load(open(f'{ROOT}/app/src/main/assets/data.json'))
data['chips']=out
json.dump(data, open(f'{ROOT}/app/src/main/assets/data.json','w'), ensure_ascii=False)

print(f'before={before} removed_garbage_mangled={len(removed)} {removed}')
print(f'exact_dupes_removed={len(deduped)} {deduped}')
print(f'jz_added={jz_added} after={len(out)}')
print('by mfr', collections.Counter(c['mfr'] for c in out))
print('by type', collections.Counter(c['type'] for c in out))
print('storage null', [c['code'] for c in out if c['storage'] is None])
print('micron total', sum(1 for c in out if c['mfr']=='Micron'),
      'jz', sum(1 for c in out if c['code'].startswith('JZ')))
