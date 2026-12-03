"""Extrait du jar MCA universal un jar par plateforme, classes remises en net.conczin.mca (pour compiler Better MCA).
Usage : python tools/split_mca_universal.py mca-universal.jar fabric|forge out.jar"""
import sys, struct, zipfile

src, plat, out = sys.argv[1:4]
other = 'forge' if plat == 'fabric' else 'fabric'
REPL = [(f'{plat}/net/conczin/mca'.encode(), b'net/conczin/mca'), (f'{plat}.net.conczin.mca'.encode(), b'net.conczin.mca')]


def fix(b):
    for a, c in REPL:
        b = b.replace(a, c)
    return b


def fix_class(d):
    o = bytearray(d[:10])
    n = struct.unpack('>H', d[8:10])[0]
    i, k = 10, 1
    while k < n:
        t = d[i]
        if t == 1:
            ln = struct.unpack('>H', d[i + 1:i + 3])[0]
            s = fix(d[i + 3:i + 3 + ln])
            o += bytes([1]) + struct.pack('>H', len(s)) + s
            i += 3 + ln
        else:
            size = {7: 3, 8: 3, 16: 3, 19: 3, 20: 3, 3: 5, 4: 5, 9: 5, 10: 5, 11: 5, 12: 5, 17: 5, 18: 5, 15: 4, 5: 9, 6: 9}[t]
            o += d[i:i + size]
            i += size
            if t in (5, 6):
                k += 1
        k += 1
    return bytes(o + d[i:])


with zipfile.ZipFile(src) as z, zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED) as w:
    for e in z.infolist():
        n = e.filename
        if n.endswith('/') or n.startswith(other + '/') or n.startswith(other + '-mca'):
            continue
        if plat == 'fabric' and (n.startswith('META-INF/') and n != 'META-INF/MANIFEST.MF' or n == 'hotswap-agent.properties'):
            continue
        if plat == 'forge' and n in ('fabric.mod.json', 'mca.classtweaker'):
            continue
        d = z.read(n)
        if n == 'META-INF/MANIFEST.MF':
            d = b'\n'.join(l for l in d.split(b'\n') if not l.startswith(b'Fabric-Loom-Version' if plat == 'fabric' else b'Fabric-'))
        if n.startswith(plat + '/'):
            n = n[len(plat) + 1:]
            if n.endswith('.class'):
                d = fix_class(d)
        elif not n.startswith(('assets/', 'data/')) and not n.endswith(('.png', '.jar')):
            d = fix(d)
        w.writestr(n, d)
print('ok', out)
