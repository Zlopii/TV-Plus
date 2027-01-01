# TV-Plus · Built by Zlopii
"""Turns the decoded TV app into the phone app. Runs after patch.py, restyle.py and rename.py. Safe to run more than once."""
from common import *
from PIL import Image
TV,ME='app.tvplus.tv','app.tvplus.phone'
def sub(f,fn):
    s=rd(f); n=fn(s)
    if n!=s: wr(f,n); print('phone',os.path.relpath(f,A).replace('\\','/'))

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
    if 'permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK"' not in s: s=s.replace('    <uses-permission ','    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK"/>\n    <uses-permission ',1)
    return s
sub(A+'/AndroidManifest.xml',manifest)
sub(B+'BuildConfig.smali',lambda s:s.replace(TV,ME))
for v in ('values','values-iw'): sub(A+'/res/%s/strings.xml'%v,lambda s:re.sub(r'(<string name="app_name">)[^<]*',r'\g<1>'+'TV-Plus',s))

# ---- pages stand, pictures lie ----
each('orientation',lambda s:re.sub(r'invoke-virtual \{([^}]*)\}, L[\w/$]+;->setRequestedOrientation\(I\)V','invoke-static {\\1}, '+H+'->turn(Landroid/app/Activity;I)V',s))

# ---- radio goes on without the screen, films move into the small window ----
def keep(s,sig,sup,what):
    if '# tvplus: keep%d'%what in s: return s
    a,b=method(s,sig); m=s[a:b]
    if int(re.search(r'\.locals (\d+)',m).group(1))<1: m=re.sub(r'\.locals 0','.locals 1',m,count=1)
    return head(s[:a]+m+s[b:],sig,'''    # tvplus: keep%d
    const/4 v0, 0x%d

    invoke-static {p0, v0}, %s->keep(Ljava/lang/Object;I)Z

    move-result v0

    if-eqz v0, :tvp_keep%d

    invoke-super {p0}, %s

    return-void

    :tvp_keep%d
'''%(what,what,H,what,sup,what))
def watch(s):
    """Wherever the page or its window reacts to leaving and coming back."""
    sup=re.search(r'^\.super (\S+)',s,re.M).group(1)
    for w,m in ((0,'onPause'),(1,'onStop'),(2,'onStart')):
        x=re.search(r'\.method ((?:public|protected) %s\(\)V)'%m,s)
        if x: s=keep(s,x.group(1),sup+'->%s()V'%m,w)
    return s
edit('ui/Players/BasePlaybackFragment','# tvplus: keep2',watch)
for k in ('Playback','TGPlayback','TorrentPlayback'):
    if re.search(r'\.method public on(Pause|Stop)\(\)V',rd(B+'ui/Players/%sFragment.smali'%k)): may('ui/Players/%sFragment'%k,'# tvplus: keep',watch)
def halt(s):
    sup=re.search(r'^\.super (\S+)',s,re.M).group(1); sig=re.search(r'\.method ((?:protected|public) onStop\(\)V)',s).group(1)
    return keep(s,sig,sup+'->onStop()V',1)
for k in ('Playback','TGPlayback','TorrentPlayback'):
    if 'onStop()V' in rd(B+'ui/Players/%sActivity.smali'%k): may('ui/Players/%sActivity'%k,'# tvplus: keep1',halt)
def hint(s):
    a,b=method(s,'protected onUserLeaveHint()V'); m=s[a:b]; i=m.index('->onUserLeaveHint()V\n')+len('->onUserLeaveHint()V\n')
    return s[:a]+m[:i]+'\n    invoke-static {p0}, '+H+'->left(Landroid/app/Activity;)V\n'+m[i:]+s[b:]
may('ui/ParentActivity',H+'->left(',hint)

# ---- login windows ----
may('ui/IPTVLoginActivity',H+'->form(',lambda s:re.sub(r'invoke-virtual (\{\w+\}), Landroid/app/AlertDialog\$Builder;->show\(\)','invoke-static \\1, '+H+'->form(Landroid/app/AlertDialog$Builder;)',s))

# Telegram: a phone cannot scan its own screen, so its window only asks for the number
def number(s):
    a,b=method(s,'private synthetic lambda$MobilePhoneRegister$12()V'); m,n=re.subn(r'const-string (v\d+), "QR [^"]*"',r'const/4 \1, 0x0    # tvplus: no QR',s[a:b]); assert n==1
    return s[:a]+m+s[b:]
T='Tasks/Vod/Telegram/TelegramLoginActivity'
may(T,'# tvplus: no QR',number)
may(T,H+'->form(',lambda s:head(s,re.search(r'\.method (private synthetic lambda\$showInputDialog\$\d+\(Landroid/app/AlertDialog;[^\n]*)',s).group(1),'    invoke-static {p1}, '+H+'->form(Landroid/app/AlertDialog;)V\n'))

# ---- icon for round, square and themed launchers; small sign for the notification ----
R=A+'/res/'
def put(f,s):
    os.makedirs(os.path.dirname(R+f),exist_ok=True)
    if not os.path.exists(R+f) or rd(R+f)!=s: wr(R+f,s); print('phone res',f)
X='<?xml version="1.0" encoding="utf-8"?>\n'; NS='xmlns:android="http://schemas.android.com/apk/res/android"'
im=Image.open(N+'/art/mark.png').convert('RGBA'); os.makedirs(R+'drawable-xxhdpi',exist_ok=True)
c=Image.new('RGBA',(432,432),(0,0,0,0)); m=im.copy(); m.thumbnail((230,230),Image.LANCZOS); c.paste(m,((432-m.width)//2,(432-m.height)//2),m); c.save(R+'drawable-xxhdpi/tvp_fore.png')
Image.open(N+'/art/sign.png').save(R+'drawable-xxhdpi/tvp_note.png')
put('drawable-anydpi-v26/tvp_icon.xml',X+'<adaptive-icon %s><background android:drawable="@color/default_background"/><foreground android:drawable="@drawable/tvp_fore"/></adaptive-icon>\n'%NS)
assert TV not in rd(A+'/AndroidManifest.xml')

# ---- how pages come and go (see Flow.java) ----
# the original opens some pages with an animation of its own
each('one way to open',lambda s:re.sub(r'invoke-virtual (\{\w+\}), (Landroidx/core/app/ActivityOptionsCompat;)->toBundle\(\)Landroid/os/Bundle;',r'invoke-static \1, '+H+r'->way(\2)Landroid/os/Bundle;',s))
def move(ms,x0,x1,a0=1,a1=1):
    t='<translate android:fromXDelta="%s%%p" android:toXDelta="%s%%p"/>'%(x0,x1)
    if (a0,a1)!=(1,1): t+='<alpha android:fromAlpha="%s" android:toAlpha="%s"/>'%(a0,a1)
    return X+'<set %s android:duration="%d" android:interpolator="@android:interpolator/fast_out_slow_in" android:shareInterpolator="true" android:zAdjustment="%s">%s</set>\n'%(NS,ms,'top' if (a0,a1)!=(1,1) else 'normal',t)
look=''
for d,k in (('Rtl',-1),('Ltr',1)):
    n=d.lower()
    put('anim/tvp_in_%s.xml'%n,move(300,16*k,0,0,1)); put('anim/tvp_under_%s.xml'%n,move(300,0,-6*k))
    put('anim/tvp_over_%s.xml'%n,move(260,-6*k,0)); put('anim/tvp_out_%s.xml'%n,move(260,0,16*k,1,0))
    look+='    <style name="TvpPage%s" parent="@android:style/Animation.Activity">\n'%d+''.join('        <item name="android:%sAnimation">@anim/tvp_%s_%s</item>\n'%(w,f,n) for w,f in (('activityOpenEnter','in'),('activityOpenExit','under'),('activityCloseEnter','over'),('activityCloseExit','out')))+'    </style>\n'
look+='    <style name="TvpFade" parent="@android:style/Animation.Activity">\n'+''.join('        <item name="android:%sAnimation">@android:anim/%s</item>\n'%(w,f) for w,f in (('activityOpenEnter','fade_in'),('activityOpenExit','fade_out'),('activityCloseEnter','fade_in'),('activityCloseExit','fade_out')))+'    </style>\n'
sub(A+'/res/values/styles.xml',lambda s:s if 'TvpFade' in s else s.replace('</resources>',look+'</resources>'))
# on a television a card is first reached and then pressed; a finger does both at once
each('one tap',lambda s:re.sub(r'\n    invoke-virtual \{\w+, \w+\}, '+re.escape(I)+r'tv/widget/ImageCardView;->setFocusableInTouchMode\(Z\)V\n','\n',s),classes('presenter/'))
def tap(s):
    m=re.search(r"\.method private static final PresenterItem\$lambda\$[\d$]+\(ZL[^;]+Presenter\$ViewHolder;[^)]*FocusRequester;[^)]*\)\S+\n    \.locals \d+\n",s)
    return s[:m.end()]+'\n    const/4 p0, 0x0  # tvp: opens at once\n'+s[m.end():]
may('tv/app/TvComponentsKt','# tvp: opens at once',tap)
