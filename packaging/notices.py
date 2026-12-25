"""Collect installed package notices alongside the standalone Windows build."""
from pathlib import Path
from importlib.metadata import distribution
from shutil import copyfile
import sys

dest = Path('build/dist/SealView/licenses')
dest.mkdir(exist_ok=True)
copyfile('LICENSE', dest / 'SealView.txt')
copyfile(Path(sys.base_prefix) / 'LICENSE.txt', dest / 'Python.txt')
for line in Path('GovReader/requirements.txt').read_text().splitlines():
    name = line.split('==')[0]
    dist = distribution(name)
    for path in dist.files or ():
        if ('licenses' in path.parts or path.name.upper().startswith(('LICENSE', 'COPYING', 'NOTICE'))) and path.suffix not in ('.py', '.pyc'):
            target = dest / name / Path(*[p for p in path.parts if p!='..'])
            target.parent.mkdir(parents=True, exist_ok=True)
            copyfile(path.locate(), target)
    if not (dest / name).exists():
        (dest / (name+'.txt')).write_text(str(dist.metadata.get('License') or dist.metadata.get('License-Expression') or dist.metadata.get('Home-page')), encoding='utf-8')
