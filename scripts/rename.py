"""Makes this build an app of its own, installed next to the original. Safe to run more than once."""
import re,sys,os,shutil,glob
A=sys.argv[1]; N=os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
NEW='app.tvplus.tv'; OLD=re.search(r'<manifest[^>]* package="([^"]+)"',open(A+'/AndroidManifest.xml',encoding='utf8').read()).group(1)
def sub(f,fn):
    s=open(f,encoding='utf8').read(); n=fn(s)
    if n!=s: open(f,'w',encoding='utf8',newline='\n').write(n); print('renamed',os.path.relpath(f,A))
def manifest(s):
    s=s.replace(OLD,NEW)
    s=re.sub(r'android:banner="@drawable/\w+"','android:banner="@drawable/tvp_banner"',s)
    s=re.sub(r'android:(icon|logo)="@drawable/\w+"',r'android:\1="@drawable/tvp_icon"',s)
    s=re.sub(r'(<activity [^>]*android:name="com\.example\.idan\.box\.ui\.MainActivity"[^>]*android:theme=")[^"]*',r'\1@style/TvpOpen',s); assert s.count('@style/TvpOpen') in (1,2)
    if 'com.tvplus.ui.Open' not in s:
        # the TV starts the light opening screen, which starts the original main screen
        i=s.index('<activity ',s.index('<application')); i=s.rindex('<activity ',0,s.index('android:name="com.example.idan.box.ui.MainActivity"'))
        j=s.index('</activity>',i); f=re.search(r'\s*<intent-filter>(?:(?!</intent-filter>).)*LEANBACK_LAUNCHER.*?</intent-filter>',s[i:j],re.S); assert f
        s=s[:i]+'<activity android:exported="true" android:name="com.tvplus.ui.Open" android:screenOrientation="landscape" android:theme="@style/TvpOpen">'+f.group(0)+'\n        </activity>\n        '+s[i:i+f.start()]+s[i+f.end():]
    # the daily look for a new version, and Android 12's leave to install it without a question
    if 'com.tvplus.ui.Auto' not in s: s=s.replace('    </application>','        <service android:exported="false" android:name="com.tvplus.ui.Auto" android:permission="android.permission.BIND_JOB_SERVICE"/>\n    </application>')
    if 'UPDATE_PACKAGES_WITHOUT' not in s: s=s.replace('    <uses-permission ','    <uses-permission android:name="android.permission.UPDATE_PACKAGES_WITHOUT_USER_ACTION"/>\n    <uses-permission ',1)
    assert 'com.tvplus.ui.Auto' in s and 'UPDATE_PACKAGES_WITHOUT' in s and 'REQUEST_INSTALL_PACKAGES' in s and 'RECEIVE_BOOT_COMPLETED' in s
    return s
sub(A+'/AndroidManifest.xml',manifest)
sub(glob.glob(A+"/smali*/com/example/idan/box/Utils.smali")[0][:-len("Utils.smali")].replace("\\","/")+'BuildConfig.smali',lambda s:s.replace(OLD,NEW))
for v in ('values','values-iw'):
    sub(A+'/res/%s/strings.xml'%v,lambda s:re.sub(r'(<string name="app_name">)[^<]*',r'\g<1>'+'TV-Plus',s))
# pictures are drawn by art/icon.py + art/make-icon.js
os.makedirs(A+'/res/drawable-xhdpi',exist_ok=True)
for a,b in (('banner','tvp_banner'),('square','tvp_icon'),('mark','tvp_mark')): shutil.copy(N+'/art/%s.png'%a,A+'/res/drawable-xhdpi/%s.png'%b)
assert OLD==NEW or OLD not in open(A+'/AndroidManifest.xml',encoding='utf8').read()
