# TV-Plus · Built by Zlopii
"""Takes from two libraries what the new screens need: the original carried them until version 1.0.76 and no longer does.
Usage: libs.py <folder with the .aar files> <jar of the original app> <out.jar>"""
import io,re,sys,zipfile
LIBS,APP,OUT=sys.argv[1:]
ROOTS=['androidx/leanback/widget/HorizontalGridView','androidx/leanback/widget/VerticalGridView','com/squareup/picasso/']
have={n[:-6] for n in zipfile.ZipFile(APP).namelist() if n.endswith('.class')}
pool={}
for l in ('leanback-1.0.0','picasso-2.71828'):
    z=zipfile.ZipFile(io.BytesIO(zipfile.ZipFile(LIBS+'/'+l+'.aar').read('classes.jar')))
    pool.update({n[:-6]:z.read(n) for n in z.namelist() if n.endswith('.class')})
take=set(); todo=[n for n in pool if any(n==r or r.endswith('/') and n.startswith(r) for r in ROOTS)]
while todo:
    n=todo.pop()
    if n in take or n in have: continue
    take.add(n)
    todo+=[x for x in {m.decode() for m in re.findall(rb'(?:androidx/leanback|com/squareup/picasso)/[\w/$]+',pool[n])} if x in pool and not re.search(r'/R(\$\w+)?$',x)]
with zipfile.ZipFile(OUT,'w',zipfile.ZIP_DEFLATED) as o:
    for n in sorted(take): o.writestr(n+'.class',pool[n])
print(len(take),'classes')
