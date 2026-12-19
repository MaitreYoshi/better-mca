"""Fusionne le jar Fabric (remapJar) et le jar NeoForge de Better MCA 1.21.1 en un seul jar.
Usage : python tools/merge_platforms.py fabric.jar neoforge.jar out.jar
Les classes passent sous fabric/ ou neoforge/ : Fabric est en intermediary, NeoForge en mojmap."""
import sys, os, re, zipfile, subprocess, glob, tempfile

here = os.path.dirname(os.path.abspath(__file__))
fab, neo, out = sys.argv[1:4]
JAVA = os.path.join(os.environ.get('JDK21', 'C:/Users/user/.jdks/ms-21.0.10'), 'bin', 'java')
g = os.path.expanduser('~/.gradle/caches/modules-2/files-2.1/org.ow2.asm')
cp = ';'.join(glob.glob(f'{g}/{n}/9.9.1/*/{n}-9.9.1.jar')[0] for n in ('asm', 'asm-commons', 'asm-tree'))
tmp = tempfile.mkdtemp()

def reloc(src, prefix):
    dst = os.path.join(tmp, prefix + '.jar')
    subprocess.run([JAVA, '-cp', cp, os.path.join(here, 'RelocateMca.java'), src, dst, prefix, 'com.maitreyoshi.mcavie'], check=True)
    return zipfile.ZipFile(dst)

MIX = re.compile(r'\bbetter_mca((?:\.[a-z]+)?\.mixins\.json)')
o = zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED)
seen = {}
def put(name, data, plat):
    if name in seen:
        if seen[name] != data: print('DIFFERENT, version Fabric gardee :', name)
        return
    seen[name] = data; o.writestr(name, data)

for plat, src in (('fabric', fab), ('neoforge', neo)):
    z = reloc(src, plat)
    for n in z.namelist():
        d = z.read(n)
        if n in ('fabric.mod.json', 'META-INF/neoforge.mods.toml'):
            d = MIX.sub(rf'better_mca.{plat}\1', d.decode('utf-8')).encode('utf-8')
        elif n == 'META-INF/MANIFEST.MF' and plat != 'fabric':
            continue
        put(MIX.sub(rf'better_mca.{plat}\1', n), d, plat)
o.close()
print('ok', out)
