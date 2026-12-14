# Un jar por artefacto (la versión más nueva de la caché de Gradle), para ejecutar bundletool.
import glob, os, re, sys
best = {}
for jar in glob.glob(sys.argv[1] + '/*/*/*/*/*.jar'):
    group, name, version = jar.replace('\\', '/').split('/')[-5:-2]
    if jar.endswith('-sources.jar'):
        continue
    key = [(int(x), '') if x.isdigit() else (-1, x) for x in re.split(r'[.\-]', version)]
    if (group, name) not in best or key > best[group, name][0]:
        best[group, name] = (key, jar.replace('\\', '/'))
open(sys.argv[2], 'w').write('-cp\n"%s"\n' % ';'.join(j for _, j in best.values()))
