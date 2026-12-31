"""Turns the decoded TV app into the phone app. Runs after patch.py, restyle.py and rename.py. Safe to run more than once."""
import re,sys,os,glob
from PIL import Image
A=sys.argv[1]; N=os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
H='Lcom/tvplus/ui/Hooks;'
TV,ME='app.tvplus.tv','app.tvplus.phone'
def rd(f): return open(f,encoding='utf8').read()
def sub(f,fn):
    s=rd(A+f); n=fn(s)
    if n!=s: open(A+f,'w',encoding='utf8',newline='\n').write(n); print('phone',f)
def method(s,sig):
    a=s.index('.method '+sig); return a,s.index('.end method',a)

# ---- an app of its own ----
CFG='orientation|screenLayout|screenSize|smallestScreenSize|layoutDirection|keyboard|keyboardHidden|navigation|uiMode'
def manifest(s):
    s=s.replace(TV,ME)
    s=re.sub(r'\s*<category android:name="android.intent.category.LEANBACK_LAUNCHER"/>','',s)
    s=re.sub(r' android:banner="[^"]*"','',s)
    # voice search uses the phone's own dialog; nothing here records
    s=re.sub(r'\s*<uses-permission android:name="android.permission.RECORD_AUDIO"/>','',s)
    def act(m):
        t=m.group(0); name=re.search(r'android:name="([^"]*)"',t).group(1)
        t=re.sub(r' android:configChanges="[^"]*"','',t); t=t.replace('<activity ','<activity android:configChanges="%s" '%CFG,1)
        lies=re.search(r'\.Players\.|YoutubeTrailer|DownloaderServer|\.Webview\.',name)
        t=re.sub(r' android:screenOrientation="[^"]*"','',t)
        t=t.replace('<activity ','<activity android:screenOrientation="%s" '%('sensorLandscape' if lies and not name.endswith('Players.PlaybackActivity') else 'behind' if lies else 'portrait'),1)
        if name.endswith('ui.MainActivity') and 'supportsPictureInPicture' not in t: t=t.replace('<activity ','<activity android:supportsPictureInPicture="true" android:resizeableActivity="true" android:launchMode="singleTop" ',1)
        return t
    s=re.sub(r'<activity [^>]*>',act,s)
    # Android itself shows the opening picture: the icon leads straight to Home, without a window in between
    m=re.search(r'\s*<activity [^>]*android:name="com\.tvplus\.ui\.Open"[^>]*>(\s*<intent-filter>.*?</intent-filter>)\s*</activity>',s,re.S)
    if m:
        s=s[:m.start()]+s[m.end():]; i=s.index('</activity>',s.index('android:name="com.example.idan.box.ui.MainActivity"'))+len('</activity>')
        s=s[:i]+'\n        <activity-alias android:exported="true" android:name="com.tvplus.ui.Open" android:targetActivity="com.example.idan.box.ui.MainActivity">'+m.group(1)+'\n        </activity-alias>'+s[i:]
    # a font for emoji nobody needs was fetched at every start
    s=re.sub(r'\s*<meta-data android:name="androidx\.emoji2\.text\.EmojiCompatInitializer"[^>]*/>','',s)
    if 'com.tvplus.ui.Sound' not in s: s=s.replace('    </application>','        <service android:exported="false" android:foregroundServiceType="mediaPlayback" android:name="com.tvplus.ui.Sound"/>\n    </application>')
    if 'permission.FOREGROUND_SERVICE"' not in s: s=s.replace('    <uses-permission ','    <uses-permission android:name="android.permission.FOREGROUND_SERVICE"/>\n    <uses-permission ',1)
    return s
sub('/AndroidManifest.xml',manifest)
sub('/smali/com/example/idan/box/BuildConfig.smali',lambda s:s.replace(TV,ME))
for v in ('values','values-iw'): sub('/res/%s/strings.xml'%v,lambda s:re.sub(r'(<string name="app_name">)[^<]*',r'\g<1>'+'TV-Plus',s))

# ---- pages stand, pictures lie ----
n=0
for f in glob.glob(A+'/smali*/com/example/**/*.smali',recursive=True):
    s=rd(f); t=re.sub(r'invoke-virtual \{([^}]*)\}, L[\w/$]+;->setRequestedOrientation\(I\)V','invoke-static {\\1}, '+H+'->turn(Landroid/app/Activity;I)V',s)
    if t!=s: open(f,'w',encoding='utf8',newline='\n').write(t); n+=1
print('orientation in',n)

# ---- radio goes on without the screen, films move into the small window ----
B='/smali/com/example/idan/box/'
def keep(s,cls,sig,sup,what,rest='    return-void\n'):
    if '# tvplus: keep%d'%what in s: return s
    a,b=method(s,sig); m=s[a:b]; i=re.search(r'\.locals (\d+)\n(?:\s*\.annotation.*?\.end annotation\n)?',m,re.S); nl=int(i.group(1))
    if nl<2: m=m[:i.start()]+m[i.start():i.end()].replace('.locals %d'%nl,'.locals 2',1)+m[i.end():]; i=re.search(r'\.locals (\d+)\n(?:\s*\.annotation.*?\.end annotation\n)?',m,re.S)
    c='''
    # tvplus: keep%d
    const/4 v0, 0x%d

    invoke-static {p0, v0}, %s->keep(Ljava/lang/Object;I)Z

    move-result v0

    if-eqz v0, :tvp_keep%d

    invoke-super {p0}, %s

%s
    :tvp_keep%d
'''%(what,what,H,what,sup,rest,what)
    return s[:a]+m[:i.end()]+c+m[i.end():]+s[b:]
for k in ('Playback','TGPlayback','TorrentPlayback'):
    f=B+'ui/Players/%sFragment.smali'%k
    def go(s):
        sup=re.search(r'^\.super (\S+)',s,re.M).group(1)
        for w,m in ((0,'onPause'),(1,'onStop'),(2,'onStart')): s=keep(s,k,'public %s()V'%m,sup+'->%s()V'%m,w)
        return s
    sub(f,go)
def stop(s):
    sup=re.search(r'^\.super (\S+)',s,re.M).group(1)
    sig=re.search(r'\.method ((?:protected|public) onStop\(\)V)',s).group(1)
    return keep(s,'',sig,sup+'->onStop()V',1)
for k in ('Playback','TGPlayback','TorrentPlayback'):
    if 'onStop()V' in rd(A+B+'ui/Players/%sActivity.smali'%k): sub(B+'ui/Players/%sActivity.smali'%k,stop)
def hint(s):
    if H in s: return s
    a,b=method(s,'protected onUserLeaveHint()V'); m=s[a:b]; i=m.index('->onUserLeaveHint()V\n')+len('->onUserLeaveHint()V\n')
    return s[:a]+m[:i]+'\n    invoke-static {p0}, '+H+'->left(Landroid/app/Activity;)V\n'+m[i:]+s[b:]
sub(B+'ui/LeanbackActivity.smali',hint)

# ---- from Android 11 on the download folder is open without asking; before that only this one question ----
def ask(s):
    a,b=method(s,'public onStart()V'); m=s[a:b]
    if '# tvplus: ask' in m: return s
    m=m.replace('"android.permission.RECORD_AUDIO"','"android.permission.WRITE_EXTERNAL_STORAGE"')
    m=re.sub(r'(    if-lt v0, v2, (:cond_\d+)\n\n)(    const-string v0, "android.permission.WRITE)',r'\1    # tvplus: ask\n    const/16 v2, 0x1e\n\n    if-ge v0, v2, \2\n\n\3',m)
    assert '# tvplus: ask' in m
    return s[:a]+m+s[b:]
sub(B+'ui/MainFragment.smali',ask)

# ---- the old sound bars listen through the microphone; they are not shown any more ----
def deaf(s):
    if '# tvplus: deaf' in s: return s
    a,b=method(s,'public setAudioSessionId(I)V'); m=s[a:b]; i=re.search(r'\.locals \d+\n',m).end()
    return s[:a]+m[:i]+'\n    # tvplus: deaf\n    return-void\n'+m[i:]+s[b:]
f=glob.glob(A+'/smali*/com/gauravk/audiovisualizer/base/BaseVisualizer.smali')[0].replace('\\','/')[len(A.replace('\\','/')):]
sub(f,deaf)

# ---- login windows ----
for f in ('ui/IPTVLoginActivity$1','Tasks/Vod/Telegram/TelegramLoginActivity$4','Tasks/Vod/Telegram/TelegramLoginActivity$5','Tasks/Vod/Telegram/TelegramLoginActivity$6','Tasks/Vod/Telegram/TelegramLoginActivity$7'):
    sub(B+f+'.smali',lambda s:re.sub(r'invoke-virtual (\{\w+\}), Landroid/app/AlertDialog\$Builder;->show\(\)','invoke-static \\1, '+H+'->form(Landroid/app/AlertDialog$Builder;)',s))

# ---- settings over the whole width ----
R=A+'/res/'
def wr(f,s):
    os.makedirs(os.path.dirname(R+f),exist_ok=True)
    if os.path.exists(R+f) and rd(R+f)==s: return
    open(R+f,'w',encoding='utf8',newline='\n').write(s); print('phone res',f)
s=rd(R+'layout/leanback_settings_fragment.xml'); wr('layout/leanback_settings_fragment.xml',s.replace('android:layout_width="@dimen/lb_settings_pane_width"','android:layout_width="match_parent"'))

# ---- icon for round, square and themed launchers; small sign for the notification ----
X='<?xml version="1.0" encoding="utf-8"?>\n'; NS='xmlns:android="http://schemas.android.com/apk/res/android"'
im=Image.open(N+'/art/mark.png').convert('RGBA'); os.makedirs(R+'drawable-xxhdpi',exist_ok=True)
c=Image.new('RGBA',(432,432),(0,0,0,0)); m=im.copy(); m.thumbnail((230,230),Image.LANCZOS); c.paste(m,((432-m.width)//2,(432-m.height)//2),m); c.save(R+'drawable-xxhdpi/tvp_fore.png')
Image.open(N+'/art/sign.png').save(R+'drawable-xxhdpi/tvp_note.png')
wr('drawable-anydpi-v26/tvp_icon.xml',X+'<adaptive-icon %s><background android:drawable="@color/default_background"/><foreground android:drawable="@drawable/tvp_fore"/></adaptive-icon>\n'%NS)
assert TV not in rd(A+'/AndroidManifest.xml')
