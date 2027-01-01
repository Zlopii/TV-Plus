# TV-Plus · Built by Zlopii
"""Repairs mistakes of the original app, in both versions. Runs after patch.py (and phone.py), before brand.py. Safe to run more than once.
The code that is called lives in src/tv/com/tvplus/ui/Fix.java."""
from common import *
G=I+'model/VodGridItem;'; V=I+'model/Video;'; PF=I+'ui/SettingsFragment$PrefFragment;'

# ---- copies of an item keep their level (a film looked like the library it came from) ----
may('model/VodGridItem$VideoBuilder',F+'->level(',lambda s:head(s,'public build()'+G,'    invoke-static/range {p0 .. p0}, '+F+'->level('+I+'model/VodGridItem$VideoBuilder;)V\n'))
def copies(s):
    s,n=re.subn(r'(\.method public static MapVodGridItem(?!Timestemp)\w*\('+re.escape(G)+r'[^)]*\)'+re.escape(G)+r'\n    \.locals \d+\n)',r'\1\n    invoke-static {p0}, '+F+'->from('+G+')V\n',s); assert n
    return s
may('Utils',F+'->from(',copies)

# ---- a lost connection is not the end of the film ----
def far(s):
    a,b=method(s,'public releasePlayer()V'); m=s[a:b]
    for x,y in (('getDuration','length'),('getCurrentPosition','at')):
        m,n=re.subn(r'invoke-interface (\{\w+\}), (Landroidx/media3/exoplayer/ExoPlayer;)->%s\(\)J'%x,r'invoke-static \1, '+F+r'->%s(\2)J'%y,m); assert n==1,(x,n)
    return s[:a]+m+s[b:]
for k in ('Playback','TGPlayback','TorrentPlayback'): may('ui/Players/%sFragment'%k,F+'->length(',far)
may('player/expoPlayerHelper',F+'->error(',lambda s:head(s,'public onPlayerError(Landroidx/media3/common/PlaybackException;)V',stop('invoke-static {p1}, '+F+'->error(Landroidx/media3/common/PlaybackException;)Z','go')))
# a page that goes away takes its player along
may('ui/Players/BasePlaybackFragment',H+'->gone(',lambda s:head(s,'public onDestroyView()V','    invoke-static {p0}, '+H+'->gone(Landroidx/fragment/app/Fragment;)V\n'))
W=I+'Classes/WebapiSingleton;->clear'
def clean(s):
    a,b=method(s,'public releasePlayer()V'); m=s[a:b]; L=r'\s+(?:\.line \d+\s+)?'
    m,n=re.subn(r'invoke-static \{\}, '+re.escape(W)+r'CookieJar\(\)V'+L+r'invoke-static \{\}, '+re.escape(W)+r'Headers\(\)V'+L+r'invoke-static \{\}, '+re.escape(W)+r'BasicToken\(\)V','invoke-static/range {p0 .. p0}, '+F+'->clean(Ljava/lang/Object;)V',m); assert n==1,n
    return s[:a]+m+s[b:]
may('ui/Players/PlaybackFragment',F+'->clean(',clean)

# ---- a film starts sooner and stays out of the memory ----
LC='Landroidx/media3/exoplayer/DefaultLoadControl$Builder;'
def buffer(s):
    for a,b in (('setBufferDurationsMs(IIII)','buffer(%sIIII)'),('setBackBuffer(IZ)','past(%sIZ)')):
        s,n=re.subn(r'invoke-virtual(/range)? (\{[^}]*\}), '+re.escape(LC+'->'+a+LC),lambda m:'invoke-static%s %s, %s->%s%s'%(m.group(1) or '',m.group(2),F,b%LC,LC),s); assert n,a
    return s
may('ui/Players/PlaybackFragment',F+'->buffer(',buffer)

# ---- requests share their connections ----
C='Lokhttp3/OkHttpClient;'
def net(s):
    s=re.sub(r'invoke-virtual (\{\w+\}), Lokhttp3/OkHttpClient\$Builder;->build\(\)'+C,r'invoke-static \1, '+F+'->client(Lokhttp3/OkHttpClient$Builder;)'+C,s)
    return re.sub(r'new-instance (\w+), '+C+r'\n((?:\s*\n|\s*\.line \d+\n)*)\s*invoke-direct \{\1\}, '+C+r'-><init>\(\)V',r'invoke-static {}, '+F+'->plain()'+C+r'\n\n    move-result-object \1',s)
each('network',net)

# ---- items without the mark "can be played" ----
each('null safe',lambda s:re.sub(r'(iget-object (\w+), \w+, \S+->isPlay:Ljava/lang/String;\n(?:\s*\n|\s*\.line \d+\n)*\s*const-string(?:/jumbo)? (\w+), "yes"\n(?:\s*\n|\s*\.line \d+\n)*\s*invoke-virtual \{)\2, \3(\}, Ljava/lang/String;->equals\()',r'\1\3, \2\4',s))

# ---- menus of the cards ----
def menu(s):
    # the step that deletes a list, found by what it does: its number and what it is given change from version to version
    sig,par=next((m.group(1),m.group(2)) for m in re.finditer(r'\.method (p\w+ synthetic lambda\$onMenuItemClick\$\d+\(([^)]*)\)V)\n(?:(?!\.end method).)*?myIPTVAsyncRemoveTask;->removeItem\(',s,re.S))
    item='p%d'%(1+re.findall(r'L[^;]+;|[IZ]',par).index('Landroid/view/MenuItem;'))
    a,b=method(s,sig); i=s.index('\n',a); K=I+'presenter/VodCardPresenter$VodCardViewHolder;'
    s=s[:i]+"""
    .locals 2

    iget-object v0, p0, %s->mFragmentActivity:Landroidx/fragment/app/FragmentActivity;

    iget-object v1, p0, %s->mVideo:%s

    invoke-static {%s, v0, v1}, %s->delete(Landroid/view/MenuItem;Landroidx/fragment/app/FragmentActivity;%s)V

    return-void
"""%(K,K,G,item,F,G)+s[b:]
    n=[0]
    def none(m): n[0]+=1; return m.group(0)+'\n    if-nez %s, :tvp_there%d\n\n    return-void\n\n    :tvp_there%d\n'%(m.group(1),n[0],n[0])
    return re.sub(r'myIPTVAsyncRemoveTask;->getItem\(Landroid/app/Activity;Ljava/lang/String;\)Ljava/util/ArrayList;\n\s*move-result-object (\w+)\n',none,s)
may('presenter/VodCardPresenter$VodCardViewHolder',F+'->delete(',menu)
may('Utils',F+'->unfav(',lambda s:head(s,'public static removeVideoFromFav(Landroidx/fragment/app/Fragment;Ljava/lang/Object;)V','    invoke-static {p1}, '+F+'->unfav(Ljava/lang/Object;)V\n'))

# ---- windows: first OK, BACK, language ----
def windows(s):
    s=re.sub(r'invoke-virtual (\{\w+\}), Landroid/app/AlertDialog\$Builder;->show\(\)Landroid/app/AlertDialog;','invoke-static \\1, '+F+'->show(Landroid/app/AlertDialog$Builder;)Landroid/app/AlertDialog;',s)
    return re.sub(r'invoke-virtual (\{\w+\}), Landroid/app/(?:Alert|Progress)Dialog;->show\(\)V','invoke-static \\1, '+F+'->show(Landroid/app/AlertDialog;)V',s)
each('windows',windows)
may('Utils',F+'->cancelled(',lambda s:head(s,re.search(r'\.method (static synthetic lambda\$ShowPasswordDialog\$\d+\(\S*OnAlertDialogPasswordCallbackCompleted;Landroid/content/DialogInterface;I\)V)',s).group(1),'    invoke-static {}, '+F+'->cancelled()V\n'))
# "cancel" in the password window is not a wrong password
each('cancelled passwords',lambda s:s if F+'->quiet(' in s or 'onAlertDialogPasswordCallbackCompleted(Ljava/lang/String;)V' not in s else
    re.sub(r'(\.method public final onAlertDialogPasswordCallbackCompleted\(Ljava/lang/String;\)V\n    \.locals )\d+\n',lambda m:m.group(1)+'1\n'+stop('invoke-static {p1}, '+F+'->quiet(Ljava/lang/String;)Z','said'),s),
    [f for f in classes('ui/') if 'SettingsFragment$PrefFragment$$ExternalSyntheticLambda' in f])
def again(s):
    return head(s,'public onPreferenceTreeClick(Landroidx/preference/Preference;)Z','    invoke-static {p0, p1}, '+F+'->again(Landroidx/preference/PreferenceFragment;Landroidx/preference/Preference;)Z\n\n    move-result v0\n\n    if-eqz v0, :tvp_first\n\n    const/4 v0, 0x1\n\n    return v0\n\n    :tvp_first\n')
may('ui/SettingsFragment$PrefFragment',F+'->again(',again)
def back(s):
    assert 'public onBackPressed()V' not in s
    return s.rstrip()+'''

.method public onBackPressed()V
    .locals 1

    invoke-static {p0}, %s->back(Landroid/app/Activity;)Z

    move-result v0

    if-nez v0, :tvp_done

    invoke-super {p0}, Landroid/app/Activity;->onBackPressed()V

    :tvp_done
    return-void
.end method
'''%F
may('ui/SettingsActivity',F+'->back(',back)
def settings(s):
    # our own page lies over the original's list, which stays underneath and does the work
    assert 'onPostCreate(' not in s
    return s.rstrip()+"""

.method protected onPostCreate(Landroid/os/Bundle;)V
    .locals 0

    invoke-super {p0, p1}, Landroid/app/Activity;->onPostCreate(Landroid/os/Bundle;)V

    invoke-static {p0}, %s->settings(Landroid/app/Activity;)V

    return-void
.end method
"""%F
may('ui/SettingsActivity',F+'->settings(',settings)
may('Tasks/LiveTv/Channel9AsyncTask',F+'->nap(',lambda s:s.replace('Landroid/os/SystemClock;->sleep(J)V',F+'->nap(J)V'))

# ---- nothing here records: no microphone question, and the old sound bars that listened stay off. Files: only one question, and none from Android 11 on ----
may(find('com/gauravk/audiovisualizer/base/BaseVisualizer.smali'),'# tvplus: deaf',lambda s:head(s,'public setAudioSessionId(I)V','    # tvplus: deaf\n    return-void\n'))
edit(A+'/AndroidManifest.xml','<!-- tvplus: silent -->',lambda s:re.sub(r'\s*<uses-permission android:name="android.permission.RECORD_AUDIO"/>','',s).replace('</manifest>','<!-- tvplus: silent --></manifest>'))
def ask(s):
    s,n=re.subn(r'invoke-static (\{\w+, \w+\}), '+I+r'ui/MainFragment;->hasPermissions\(Landroid/content/Context;\[Ljava/lang/String;\)Z',r'invoke-static \1, '+F+'->allowed(Landroid/content/Context;[Ljava/lang/String;)Z',s); assert n
    return s.replace('"android.permission.RECORD_AUDIO"','"android.permission.WRITE_EXTERNAL_STORAGE"')
may('ui/MainFragment',F+'->allowed(',ask)

# ---- settings ----
TEXT={'action_save':'⭐שמירה','action_remove':'🗑️הסרה','preferance':'הגדרות TV-Plus','password_dialog_title':'סיסמה','password_dialog_old_hint':'הסיסמה הנוכחית (בהתחלה 1234)','password_dialog_new_password_hint':'סיסמה (בהתחלה 1234)','EXTERNAL_APPLICATIONS_CATEGORY':'אפליקציות מותקנות',
      'pref_TMDB_in_search_settings_title':'סרטים וסדרות','pref_key_TMDB_in_search':'איפה לחפש סרטים וסדרות','preference_ask_adult_password_channel':'לבקש סיסמה בכל ערוץ מסונן'}
for v in ('values','values-iw'):
    f=A+'/res/%s/strings.xml'%v; s=rd(f); t=s
    for k,x in TEXT.items(): t=re.sub(r'(<string name="%s">)[^<]*'%k,lambda m:m.group(1)+x,t)
    t=t.replace('אפלקצ','אפליקצ').replace('בלחיצה על הכפתור הבנתי','בלחיצה על הכפתור אוקיי').replace('. .אם','. אם').replace(' ,',', ').replace(',  ',', ')
    if t!=s: wr(f,t); print('texts',v)

# ---- channels, guide and sources come from the repository of TV-Plus; the app no longer asks the maker of the original for anything ----
# These must fit: an app that looks in two places is worse than no new version, so edit() and asserts instead of may().
def places(s):
    for old,ours in ((r'App_\w+Version','channels'),(r'App_Strem\w+','sources'),(r'getEpgUrl','book')):
        s=re.sub(re.escape(I)+r'Utils;->'+old+r'\(\)Ljava/lang/String;',F+'->'+ours+'()Ljava/lang/String;',s)
    return s
each('own addresses',places)
# the address the original had for its guide, in a method nobody calls any more
def guide_at(s):
    a,b=method(s,'public static getEpgUrl()Ljava/lang/String;'); m,n=re.subn(r'const-string (\w+), "[^"]*"',r'const-string \1, "tv-guide"',s[a:b]); assert n==1
    return s[:a]+m+s[b:]
edit('Utils','"tv-guide"',guide_at)
OLD=K.lower()+'/'; assert len(OLD)==len('tv-guide/')   # the original compares a fixed number of letters
each('names in the guide',lambda s:re.sub(r'(const-string(?:/jumbo)? \w+, )"%s"'%re.escape(OLD),r'\1"tv-guide/"',s))
each('who is asking',lambda s:re.sub(r'"%s/[\d.]+ \(http[^")]*\)"'%re.escape(K),'"TV-Plus (https://github.com/Zlopii/TV-Plus)"',s))
# no reports about the user's device to somebody else
edit('Log/AppLog','# tvplus: no report',lambda s:head(s,'public static sendLog(Landroid/app/Activity;)V','    # tvplus: no report\n    return-void\n'))
every=''.join(rd(f) for f in classes())
for n in ('channels','sources','book'): assert F+'->'+n+'()' in every,'nobody asks for '+n
assert not re.search(r'Utils;->(App_\w+Version|App_Strem\w+|getEpgUrl)\(\)',every) and '"%s"'%OLD not in every
print('skipped:',len(skipped))

# ---- the window that waits for the sources of a film ----
def wait(s):
    a,b=method(s,'protected onCreate(Landroid/os/Bundle;)V'); m=s[a:b]; i=m.rindex('    return-void')
    return s[:a]+m[:i]+'    invoke-static {p0}, '+F+'->waiting(Landroid/app/Dialog;)V\n\n'+m[i:]+s[b:]
may('ui/CenteredProgressDialog',F+'->waiting(',wait)

# ---- Telegram: whoever closed the QR code found nothing else on the next visit ----
TG='Tasks/Vod/Telegram/TelegramLoginActivity'
may(TG,F+'->qr(',lambda s:head(s,'private static ask4QR()V','    invoke-static {}, '+F+'->qr()V\n'))
may(TG,F+'->stale(',lambda s:head(s,'public onAuthorizationStateUpdated(Lorg/drinkless/tdlib/TdApi$AuthorizationState;)V',stop('invoke-static {p0, p1}, '+F+'->stale(Landroid/app/Activity;Lorg/drinkless/tdlib/TdApi$AuthorizationState;)Z','stale')))
def guide(s):
    a,b=method(s,re.search(r'public static get\w+Upcoming\(Ljava/lang/String;\)Ljava/util/List;',s).group(0)); m=s[a:b]
    m=re.sub(r'(invoke-static \{(\w+), (\w+)\}, '+I+r'EPG/\w+EpgCache;->getUpcoming\(Landroid/content/Context;Ljava/lang/String;\)Ljava/util/List;\s+move-result-object )\w+\n',
        lambda x:x.group(1)+x.group(2)+'\n\n    invoke-static {%s, %s}, '%(x.group(2),x.group(3))+F+'->guide(Ljava/util/List;Ljava/lang/String;)Ljava/util/List;\n\n    move-result-object '+x.group(3)+'\n',m)
    return s[:a]+m+s[b:]
may('EPG/EPG_Utils',F+'->guide(',guide)
may('EPG/EPG_Utils',F+'->named(',lambda s:head(s,'public static setEpgToChannel('+I+'model/Video;)'+I+'model/Video;','    invoke-static {p0}, '+F+'->named('+I+'model/Video;)V\n'))

# the web sources stand in line four at a time, and one that hangs holds up the whole search: all at once, and a limit to the waiting
def ask_all(s):
    s=re.sub(r'const/4 (\w+), 0x4(\s+(?:\.line \d+\s+)?invoke-static \{\1\}, Ljava/util/concurrent/Executors;->newFixedThreadPool\(I\))',r'const/16 \1, 0xc\2',s)
    return re.sub(r'invoke-interface (\{\w+\}), Ljava/util/concurrent/Future;->get\(\)Ljava/lang/Object;',r'invoke-static \1, '+F+'->answer(Ljava/util/concurrent/Future;)Ljava/lang/Object;',s)
may('Tasks/Torrentz/servers/RiveStream',F+'->answer(',ask_all)
