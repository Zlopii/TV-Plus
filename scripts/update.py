# TV-Plus · Built by Zlopii
"""The robot's first step: is there a newer original, is it genuine, and which version is it?

Usage: update.py <folder>   Writes <folder>/original.apk and prints key=value lines for GitHub Actions.
Needs ORIGINAL_NEWS (address of the maker's version file; it also holds the download link) and ANDROID_BUILD_TOOLS.
Without a newer version it fetches the one that TV-Plus is built on only if FETCH=always (to build TV-Plus again).
LOOK=1 only compares the numbers and downloads nothing.
SKIP names a version that is already known not to fit.
"""
import base64,os,re,subprocess,sys,urllib.request
# certificate of the maker of the original app; a file signed by anyone else is never used
MAKER='0e418ec3f702a4d2cd72c077c756d86bb2750df098be5ff218d4a8a7781fb8d5'
num=lambda v:[int(x) for x in re.findall(r'\d+',v)]
def info(f):
    bt=os.environ['ANDROID_BUILD_TOOLS']; x='.exe' if os.name=='nt' else ''
    a=subprocess.run([bt+'/aapt'+x,'dump','badging',f],capture_output=True,text=True,encoding='utf8',errors='replace').stdout
    c=subprocess.run(['java','-jar',bt+'/lib/apksigner.jar','verify','--print-certs',f],capture_output=True,text=True)
    m=re.search(r"package: name='([^']+)'.*?versionName='([^']+)'",a); s=re.findall(r'certificate SHA-256 digest: (\w+)',c.stdout)
    return m and m.group(1),m and m.group(2),c.returncode==0 and s==[MAKER]
def load(u,f=None):
    q=urllib.request.Request(u,headers={'User-Agent':'Mozilla/5.0'})
    with urllib.request.urlopen(q,timeout=60) as r:
        if not f: return r.read().decode('utf8','replace')
        with open(f,'wb') as o:
            while (b:=r.read(1<<20)): o.write(b)
def size(u):
    """How big the file is that the maker offers now; 0 if nobody says."""
    try:
        with urllib.request.urlopen(urllib.request.Request(u,method='HEAD',headers={'User-Agent':'Mozilla/5.0'}),timeout=60) as r: return int(r.headers.get('Content-Length') or 0)
    except Exception as e: print('size unknown:',e,file=sys.stderr); return 0
def main():
    out=sys.argv[1]; os.makedirs(out,exist_ok=True); base=open('BASE').read().strip(); skip=os.environ.get('SKIP','')
    news=load(os.environ['ORIGINAL_NEWS'])   # not strict JSON, so it is read with patterns
    said=max(re.findall(r'"(?:dropVersion|telegramVersion)"\s*:\s*"([\d.]+)"',news),key=num)
    link=base64.b64decode(re.search(r'"file"\s*:\s*"(aHR0[\w+/=]+)"',news).group(1)).decode()
    # the maker may put up a new file before changing the number, so the file counts as well
    now=size(link); other=now>0 and now!=int(open('BASE-SIZE').read())
    newer=num(said)>num(base) and num(said)!=num(skip) or other
    print(f'original {said}{" (another file)" if other else ""}, built on {base}, skip {skip}',file=sys.stderr)
    again=os.environ.get('FETCH')=='always'
    if (newer or again) and not os.environ.get('LOOK'):
        f=out+'/original.apk'; load(link,f)
        name,v,ok=info(f)
        if not ok: os.remove(f); sys.exit(f'refused: {name} {v} is not signed by the maker of the original')
        print(f'the file is {v}',file=sys.stderr)
        said=v; newer=num(v)>num(base) and num(v)!=num(skip)
        if again and not newer and num(v)!=num(base): os.remove(f); sys.exit(f'the maker offers {v}, this TV-Plus needs {base}: build it on a computer that has that file')
    print('version='+said); print('newer='+str(newer).lower())
main()
