"""Takes out what the app never uses and shrinks its old pictures.  Usage: slim.py <decoded app> <abis, comma separated>"""
import sys,os,glob,shutil
from PIL import Image
A=sys.argv[1]; KEEP=sys.argv[2].split(',')
size=lambda:sum(os.path.getsize(os.path.join(d,f)) for d,_,fs in os.walk(A) for f in fs if not d.startswith(os.path.join(A,'build')))/1e6
was=size()
for d in glob.glob(A+'/lib/*'):
    if os.path.basename(d) not in KEEP: shutil.rmtree(d)
assert all(os.path.isdir(A+'/lib/'+k) for k in KEEP)
# a second torrent engine: only a class that nothing calls belongs to it
used=[f for f in glob.glob(A+'/smali*/com/example/**/*.smali',recursive=True) if '/frostwire/' not in f.replace('\\','/') and 'frostwire' in open(f,encoding='utf8').read()]
assert not used,used
for f in glob.glob(A+'/lib/*/libjlibtorrent*'): os.remove(f)
# pictures: no larger than a tile can show, as WebP. The name stays, so everything that asks for them still finds them
n=0
for f in glob.glob(A+'/res/drawable*/*'):
    b,x=os.path.splitext(f)
    if x.lower() not in('.png','.jpg','.jpeg') or b.endswith('.9') or os.path.basename(b).startswith('tvp_') or os.path.getsize(f)<12000: continue
    i=Image.open(f); i=i.convert('RGBA' if i.mode in('RGBA','LA','P','PA') else 'RGB'); i.thumbnail((640,640),Image.LANCZOS)
    i.save(b+'.webp',quality=82,method=6)
    if os.path.getsize(b+'.webp')<os.path.getsize(f): os.remove(f); n+=1
    else: os.remove(b+'.webp')
print('pictures %d, %.1f MB -> %.1f MB'%(n,was,size()))
