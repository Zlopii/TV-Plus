"""Gives the decoded app the TV-Plus name everywhere a person or a file system can see it. Safe to run more than once."""
import re,sys,os,glob
A=sys.argv[1]; B=A+'/smali/com/example/idan/box/'
def sub(f,fn):
    s=open(f,encoding='utf8').read(); n=fn(s)
    if n!=s: open(f,'w',encoding='utf8',newline='\n').write(n); print('named',os.path.relpath(f,A))
# folders, downloads, backup and the name sent with requests
def strings(s):
    return re.sub(r'^(\s*(?:const-string|\.field)[^"\n]*")([^\n]*)$',lambda m:m.group(1)+re.sub('[mM]ediaBox','TV-Plus',m.group(2)),s,flags=re.M) if re.search('[mM]ediaBox',s) else s
for f in glob.glob(B+'**/*.smali',recursive=True): sub(f,strings)
for v in ('values','values-iw'):
    def text(s):
        s=re.sub(r'(<string name="(?:app_name|browse_title)">)[^<]*',r'\g<1>TV-Plus',s)
        # the original maker's support address is not the one for this version
        return re.sub(r'\n[^\n<>]*originalIL@ *"</string>','\n"</string>',s)
    sub(A+'/res/%s/strings.xml'%v,text)
# this app counts its own versions (file VERSION); the number stays above the original's
v=os.environ.get('TVPLUS_VERSION') or open(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))+'/VERSION').read().strip(); n=[int(x) for x in v.split('.')]
sub(A+'/apktool.yml',lambda s:re.sub(r'versionName: .*','versionName: '+v,re.sub(r'versionCode: .*','versionCode: %d'%(n[0]*10000+n[1]*100+n[2]),s)))
# the compiled library looks these nine functions up by name (App_original...), so they must keep it
def clean(f): return not re.search('media ?box',open(f,encoding='utf8').read().replace('App_original',''),re.I)
left=[f for p in ('/smali*/com/example/**/*.smali','/res/**/*.xml','/AndroidManifest.xml') for f in glob.glob(A+p,recursive=True) if not clean(f)]
assert not left,left
