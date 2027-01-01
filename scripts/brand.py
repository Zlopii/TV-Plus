# TV-Plus · Built by Zlopii
"""Gives the decoded app the TV-Plus name everywhere a person or a file system can see it. Safe to run more than once."""
from common import *
import shutil
NAME='[%s%s]%s'%(K[0],K[0].lower(),K[1:])
def sub(f,fn):
    s=open(f,encoding='utf8').read(); n=fn(s)
    if n!=s: open(f,'w',encoding='utf8',newline='\n').write(n); print('named',os.path.relpath(f,A))
# folders, downloads, backup and the name sent with requests; the addresses of the maker's own files stay as they are
def strings(s):
    return re.sub(r'^(\s*(?:const-string|\.field)[^"\n]*")([^\n]*)$',lambda m:m.group(0) if 'github.com/' in m.group(2) else m.group(1)+re.sub(NAME,'TV-Plus',m.group(2)),s,flags=re.M) if re.search(NAME,s) else s
for f in glob.glob(B+'**/*.smali',recursive=True): sub(f,strings)
for v in ('values','values-iw'):
    def text(s):
        s=re.sub(r'(<string name="(?:app_name|browse_title)">)[^<]*',r'\g<1>TV-Plus',s)
        # the original maker's support address is not the one for this version
        return re.sub(r'\n[^\n<>]*'+K+r'IL@ *"</string>','\n"</string>',s)
    sub(A+'/res/%s/strings.xml'%v,text)
# this app counts its own versions (file VERSION); the number stays above the original's
v=os.environ.get('TVPLUS_VERSION') or open(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))+'/VERSION').read().strip(); n=[int(x) for x in v.split('.')]
sub(A+'/apktool.yml',lambda s:re.sub(r'versionName: .*','versionName: '+v,re.sub(r'versionCode: .*','versionCode: %d'%(n[0]*10000+n[1]*100+n[2]),s)))
# the one picture that has the old name drawn into it
for f in glob.glob(A+'/res/drawable*/mbmusic.*'): os.remove(f); shutil.copy(N+'/assets/art/mbmusic.webp',os.path.splitext(f)[0]+'.webp'); print('named',os.path.relpath(f,A))
# nothing a person can read says the old name any more. Names of classes, themes and pictures stay (the compiled library even looks some of them up)
left=[]
for f in classes(): left+=[(f,x) for x in re.findall(r'const-string(?:/jumbo)? \w+, "([^\n]*)"\n',rd(f)) if K in x and '://' not in x and 'App_'+K not in x]
for v in ('values','values-iw'): left+=[(v,x) for x in re.findall(r'<string [^>]*>([^<]*)',rd(A+'/res/%s/strings.xml'%v)) if re.search(' ?'.join(K),x,re.I)]
if left: print('still named:',left[:20])
