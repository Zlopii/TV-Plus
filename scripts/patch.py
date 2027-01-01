# TV-Plus · Built by Zlopii
"""Adds the calls into the new UI layer to the decoded app. Safe to run more than once."""
from common import *
V=I+'model/Video;'
SCREEN='    invoke-static {p0}, '+H+'->screen(Landroidx/fragment/app/Fragment;)V\n\n'
def screen(s):
    sig='public onActivityCreated(Landroid/os/Bundle;)V'
    if sig in s:
        a,b=method(s,sig); m=s[a:b]
        assert m.count('return-void')==1,'more than one way out'
        return s[:a]+m.replace('    return-void',SCREEN+'    return-void')+s[b:]
    sup=re.search(r'^\.super (\S+)',s,re.M).group(1)
    return s.rstrip()+'\n\n.method public onActivityCreated(Landroid/os/Bundle;)V\n    .locals 0\n\n    invoke-super {p0, p1}, '+sup+'->onActivityCreated(Landroid/os/Bundle;)V\n\n'+SCREEN+'    return-void\n.end method\n'

# ---- the screens: home, lists, details, search ----
for f in ('ui/MainFragment','ui/VodBrowserGridFragment','ui/VodEpisodesBrowserGridFragment','ui/VideoDetailsFragment','ui/SearchVodFragment'): edit(f,H+'->screen(',screen)
for f in ('ui/SearchVodEpisodesFragment','Tasks/Torrentz/TMDB/SearchMoviedbFragment','Tasks/Torrentz/TMDB/SearchMoviedbTVFragment','Tasks/Vod/YouTube/SearchYouTubeVodFragment'): may(f,H+'->screen(',screen)
def focus(s):
    a,b=method(s,'public static isFocusOnHeader()Z')
    return s[:a]+s[a:b].replace('    return v0','    invoke-static {v0}, '+H+'->header(Z)Z\n\n    move-result v0\n\n    return v0')+s[b:]
edit('ui/MainFragment',H+'->header(',focus)
edit('ui/MainFragment',H+'->home(',lambda s:head(s,'private saveCurrentPosition(Ljava/lang/Object;'+I+'tv/widget/Row;)V',stop('invoke-static {}, '+H+'->home()Z','old')))

# ---- what is played goes through the new screens; waiting is shown in the new look ----
def utils(s):
    for x in ('Z)V','ZZ)V'): s=head(s,'public static callPlayer(Landroid/app/Activity;'+V+x,stop('invoke-static {p1}, '+H+'->play('+V+')Z','go'))
    return s
edit('Utils',H+'->play(',utils)
def spin(s):
    c='invoke-static {p0, %s, %s}, '+H+'->spinner(Landroidx/fragment/app/FragmentActivity;IZ)Z'
    s=head(s,'public static ShowSpinner(Landroidx/fragment/app/FragmentActivity;I)V','    const/4 v0, 0x1\n\n'+stop(c%('p1','v0'),'go'))
    return head(s,'public static RemoveSpinner(Landroidx/fragment/app/FragmentActivity;)V','    const/4 v0, 0x0\n\n'+stop(c%('v0','v0'),'go'))
edit('ui/SpinnerFragment',H+'->spinner(',spin)

# ---- the players get the new controls ----
PLAYERS=('Playback','TGPlayback','TorrentPlayback')
def cover(k):
    def f(s):
        a,b=method(s,'public onActivityCreated(Landroid/os/Bundle;)V'); m=s[a:b]
        i=re.search(r'->onActivityCreated\(Landroid/os/Bundle;\)V\n',m).end()
        c='\n    invoke-virtual {p0}, '+I+'ui/Players/%sFragment;->getActivity()Landroidx/fragment/app/FragmentActivity;\n\n    move-result-object p1\n\n    invoke-static {p1, p0}, %s->player(Landroid/app/Activity;Landroidx/fragment/app/Fragment;)V\n'%(k,H)
        return s[:a]+m[:i]+c+m[i:]+s[b:]
    return f
for k in PLAYERS: edit('ui/Players/%sFragment'%k,H+'->player(',cover(k))
# the players' own questions ("go on from the last place?") in the new look
for k in ('BasePlayback',)+PLAYERS:
    f='ui/Players/%sFragment'%k
    if 'Landroid/app/AlertDialog;->show()V' in rd(B+f+'.smali'):
        may(f,H+'->ask(',lambda s:re.sub(r'(    invoke-virtual \{([vp]\d+)\}, Landroid/app/AlertDialog;->show\(\)V\n)',r'\1\n    invoke-static {\2}, '+H+r'->ask(Landroid/app/AlertDialog;)V\n',s))

# ---- the opening picture stays until the new home is there ----
may('ui/MainActivity',H+'->decor(',lambda s:re.sub(r'invoke-virtual (\{\w+, \w+\}), Landroid/view/View;->setBackgroundResource\(I\)V','invoke-static \\1, '+H+'->decor(Landroid/view/View;I)V',s))

# ---- no frozen screens ----
may('presenter/VodCardPresenter$VodCardViewHolder',H+'->nap(',lambda s:s.replace('Landroid/os/SystemClock;->sleep(J)V',H+'->nap(J)V'))
may(find('iptvparser/HanduleHTML.smali'),H+'->write(',lambda s:head(s,'public writeToFile(Ljava/lang/String;Ljava/io/File;)V',stop('invoke-static {p1, p2}, '+H+'->write(Ljava/lang/String;Ljava/io/File;)Z','go')))
def db(s):
    s=head(s,'public constructor <init>(Landroid/content/Context;Ljava/lang/String;)V','    invoke-static {p1}, '+H+'->context(Landroid/content/Context;)Landroid/content/Context;\n\n    move-result-object p1\n')
    for n in ('Writable','Readable'):
        assert 'public get%sDatabase()'%n not in s
        s=s.rstrip()+'''

.method public get%sDatabase()Landroid/database/sqlite/SQLiteDatabase;
    .locals 1

    invoke-static {}, %s->db()Landroid/database/sqlite/SQLiteDatabase;

    move-result-object v0

    if-nez v0, :shared

    invoke-super {p0}, Landroid/database/sqlite/SQLiteOpenHelper;->getWritableDatabase()Landroid/database/sqlite/SQLiteDatabase;

    move-result-object v0

    invoke-static {v0}, %s->keep(Landroid/database/sqlite/SQLiteDatabase;)V

    :shared
    return-object v0
.end method
'''%(n,H,H)
    return s
may('SqlLiteHelpers/WatchDBHelper',H+'->db(',db)
def lines(t):
    a,b=method(t,'public static getStaticLiveExtra('); m=t[a:b]
    m,n=re.subn(r'(    invoke-direct \{[vp]\d+, (v\d+)\}, Ljava/io/BufferedReader;-><init>\(Ljava/io/Reader;\)V)',r'    invoke-static {\2}, '+H+r'->one(Ljava/io/Reader;)Ljava/io/Reader;\n\n    move-result-object \2\n\n\1',m)
    assert n==1
    return t[:a]+m+t[b:]
may('Utils',H+'->one(',lines)

# ---- sound bars in the app's colour, messages in the app's look ----
def looks(t):
    t=re.sub(r'(invoke-static \{[^}]*\}, )'+I+r'player/\w+;->rgbColor\(I\)I',lambda m:m.group(1)+H+'->bars(I)I',t)
    return re.sub(r'Landroid/widget/Toast;->makeText\((Landroid/content/Context;(?:Ljava/lang/CharSequence;|I)I)\)',lambda m:H+'->toast('+m.group(1)+')',t)
each('messages and bars',looks)

# ---- search opens with the keyboard; listening starts only with the microphone key ----
each('quiet search',lambda t:t if 'tvplus: quiet' in t else re.sub(r'(\.method private hasPermission\(Ljava/lang/String;\)Z\n    \.locals \d+\n)',r'\1\n    # tvplus: quiet\n    const/4 p1, 0x1\n\n    return p1\n',t),
    [f for f in classes() if re.search(r'/Search\w*Fragment\.smali$|/TelegramSearch\w*Fragment\.smali$',f) and '/tv/app/' not in f])

# ---- a channel without an address closes quietly instead of taking the app down ----
def empty(s):
    n=[0]
    def g(m):
        n[0]+=1
        return m.group(0)+'''
    # tvplus: no address
    if-eqz p1, :tvp_none

    iget-object v0, p1, %s->videoUrl:Ljava/lang/String;

    if-nez v0, :tvp_none

    const/4 p1, 0x0

    :tvp_none
'''%V
    s=re.sub(r'\.method public static callPlayer\(Landroid/app/Activity;'+V+r'Z+\)V\n    \.locals \d+\n',g,s); assert n[0]==2
    return s
may('Utils',':tvp_none',empty)

# ---- addresses that are plain numbers, and names the DNS on the web does not know ----
each('names',lambda s:s if H+'->dns(' in s else re.sub(r'(    invoke-virtual \{[vp]\d+, ([vp]\d+)\}, Lokhttp3/OkHttpClient\$Builder;->dns\(Lokhttp3/Dns;\))',r'    invoke-static {\2}, '+H+r'->dns(Lokhttp3/Dns;)Lokhttp3/Dns;\n\n    move-result-object \2\n\n\1',s),
    [B+x+'.smali' for x in ('Classes/FastWebapiSingleton','Classes/WebapiSingleton','Services/GeneralService') if os.path.exists(B+x+'.smali')]+[B+'tv/app/'+K+'Images.smali'])

# ---- news about a new version belong to the original app and point to its page ----
quiet=lambda sig:lambda s:head(s,sig,'    # tvplus: no news of the other app\n    return-void\n')
may('ui/UpdateBanner','# tvplus: no news',quiet('public static show('))
may('ui/MainFragment','# tvplus: no news',quiet('private showUpdatePopup('))
print('skipped:',len(skipped))
