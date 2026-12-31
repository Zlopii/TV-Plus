"""Adds the calls into the new UI layer to the decoded app. Safe to run more than once."""
import re,sys,glob,os
A=sys.argv[1]+'/smali/com/example/idan/box/'
H='Lcom/tvplus/ui/Hooks;'
SCREEN='    invoke-static {p0}, '+H+'->screen(Landroidx/fragment/app/Fragment;)V\n\n'
def edit(f,fn):
    s=open(A+f,encoding='utf8').read()
    if H in s: print('already',f); return
    n=fn(s)
    assert H in n and n!=s,f
    open(A+f,'w',encoding='utf8',newline='\n').write(n); print('patched',f)
def method(s,sig):
    a=s.index('.method '+sig); b=s.index('.end method',a); return a,b
def screen(s):
    sig='public onActivityCreated(Landroid/os/Bundle;)V'
    if sig in s:
        a,b=method(s,sig); m=s[a:b]
        assert m.count('return-void')==1
        return s[:a]+m.replace('    return-void',SCREEN+'    return-void')+s[b:]
    sup=re.search(r'^\.super (\S+)',s,re.M).group(1)
    return s.rstrip()+'\n\n.method public onActivityCreated(Landroid/os/Bundle;)V\n    .locals 0\n\n    invoke-super {p0, p1}, '+sup+'->onActivityCreated(Landroid/os/Bundle;)V\n\n'+SCREEN+'    return-void\n.end method\n'
for f in ['ui/MainFragment','ui/VodBrowserGridFragment','ui/VodEpisodesBrowserGridFragment','ui/VideoDetailsFragment','ui/SearchVodFragment','ui/SearchVodEpisodesFragment',
          'Tasks/Torrentz/TMDB/SearchMoviedbFragment','Tasks/Torrentz/TMDB/SearchMoviedbTVFragment','Tasks/Vod/SdarotTV/SearchSdarotVodFragment','Tasks/Vod/YouTube/SearchYouTubeVodFragment']:
    def one(s,f=f):
        s=screen(s)
        if f.endswith('/MainFragment'):
            a,b=method(s,'public static isFocusOnHeader()Z'); m=s[a:b]
            s=s[:a]+m.replace('    return v0','    invoke-static {v0}, '+H+'->header(Z)Z\n\n    move-result v0\n\n    return v0')+s[b:]
        return s
    edit(f+'.smali',one)
def head(s,sig,code):
    a,b=method(s,sig); m=s[a:b]; i=re.search(r'\.locals \d+\n',m).end()
    return s[:a]+m[:i]+'\n'+code+m[i:]+s[b:]
def guard(call,n): return '    %s\n\n    move-result v0\n\n    if-eqz v0, :tvplus_%s\n\n    return-void\n\n    :tvplus_%s\n'%(call,n,n)
def utils(s):
    c='invoke-static {p1}, '+H+'->play(Lcom/example/idan/box/model/Video;)Z'
    for x in ['Z)V','ZZ)V']: s=head(s,'public static callPlayer(Landroid/app/Activity;Lcom/example/idan/box/model/Video;'+x,guard(c,'go'))
    return s
edit('Utils.smali',utils)
def spin(s):
    c='invoke-static {p0, %s, %s}, '+H+'->spinner(Landroidx/fragment/app/FragmentActivity;IZ)Z'
    s=head(s,'public static ShowSpinner(Landroidx/fragment/app/FragmentActivity;I)V','    const/4 v0, 0x1\n\n'+guard(c%('p1','v0'),'go'))
    return head(s,'public static RemoveSpinner(Landroidx/fragment/app/FragmentActivity;)V','    const/4 v0, 0x0\n\n'+guard(c%('v0','v0'),'go'))
edit('ui/SpinnerFragment.smali',spin)
def write(s): return head(s,'public writeToFile(Ljava/lang/String;Ljava/io/File;)V',guard('invoke-static {p1, p2}, '+H+'->write(Ljava/lang/String;Ljava/io/File;)Z','go'))
edit('../../../../../smali_classes2/iptvparser/HanduleHTML.smali',write)
for n in '4567':
    def dlg(s):
        x='    iput-object v0, v1, Lcom/example/idan/box/Tasks/Vod/Telegram/TelegramLoginActivity;->alertDialog:Landroid/app/AlertDialog;\n'
        assert s.count(x)==1
        return s.replace(x,x+'\n    invoke-static {v0}, '+H+'->dialog(Landroid/app/Dialog;)V\n')
    edit('Tasks/Vod/Telegram/TelegramLoginActivity$%s.smali'%n,dlg)

# ---- start without the old welcome screen, player covers, no frozen screens ----
def main(s):
    x='    invoke-virtual {v1, v2, v0}, Landroid/content/Intent;->getBooleanExtra(Ljava/lang/String;Z)Z\n'
    assert s.count(x)==1
    return s.replace(x,'    const/4 v0, 0x0\n\n    # '+H+' starts at once\n'+x)
edit('ui/MainActivity.smali',main)
for k in ('Playback','TGPlayback','TorrentPlayback'):
    def cover(s,k=k):
        a,b=method(s,'public onActivityCreated(Landroid/os/Bundle;)V'); m=s[a:b]
        i=re.search(r'->onActivityCreated\(Landroid/os/Bundle;\)V\n',m).end()
        c='\n    invoke-virtual {p0}, Lcom/example/idan/box/ui/Players/%sFragment;->getActivity()Landroidx/fragment/app/FragmentActivity;\n\n    move-result-object p1\n\n    invoke-static {p1, p0}, %s->player(Landroid/app/Activity;Landroidx/fragment/app/Fragment;)V\n'%(k,H)
        s=s[:a]+m[:i]+c+m[i:]+s[b:]
        return s.replace('Landroid/os/SystemClock;->sleep(J)V',H+'->nap(J)V')
    edit('ui/Players/%sFragment.smali'%k,cover)
nap=lambda s:s.replace('Landroid/os/SystemClock;->sleep(J)V',H+'->nap(J)V')
edit('ui/Players/LibVLCFragment.smali',nap); edit('presenter/VodCardPresenter$VodCardViewHolder.smali',nap)
def db(s):
    s=s.replace('    const/4 v0, 0x0\n\n    const/4 v1, 0x2\n','    invoke-static {p1}, '+H+'->context(Landroid/content/Context;)Landroid/content/Context;\n\n    move-result-object p1\n\n    const/4 v0, 0x0\n\n    const/4 v1, 0x2\n',1)
    for n in ('Writable','Readable'):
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
edit('SqlLiteHelpers/WatchDBHelper.smali',db)

def pos(s):
    a,b=method(s,'private saveCurrentPosition(Ljava/lang/Object;Landroidx/leanback/widget/Row;)V')
    if H in s[a:b]: return None
    m=s[a:b]; i=re.search(r'\.locals \d+\n',m).end()
    return s[:a]+m[:i]+'\n    invoke-static {}, '+H+'->home()Z\n\n    move-result v0\n\n    if-eqz v0, :tvplus_old\n\n    return-void\n\n    :tvplus_old\n'+m[i:]+s[b:]
_f=A+'ui/MainFragment.smali'; _s=pos(open(_f,encoding='utf8').read())
if _s: open(_f,'w',encoding='utf8',newline='\n').write(_s); print('patched saveCurrentPosition')

# ---- opening picture instead of the old red background; Kan 11's own fallback stream ----
def again(f,mark,fn):
    """Like edit, for files that already carry another call."""
    t=open(A+f,encoding='utf8').read()
    if mark in t: return
    n=fn(t); assert mark in n,f
    open(A+f,'w',encoding='utf8',newline='\n').write(n); print('patched',f,mark)
for f in ('ui/MainActivity.smali','ui/MainFragment.smali'):
    again(f,H+'->decor(Landroid/view/View;I)V',lambda t:t.replace('invoke-virtual {v0, v1}, Landroid/view/View;->setBackgroundResource(I)V','invoke-static {v0, v1}, '+H+'->decor(Landroid/view/View;I)V'))
def kan(t):
    i=t.index('const/16 v5, 0x17'); x='    move-result-object v1\n    :try_end_1\n'; j=t.index(x,i)
    return t[:j]+'    move-result-object v1\n\n    invoke-static {v1}, '+H+'->found(Ljava/lang/String;)Ljava/lang/String;\n\n'+t[j:]
again('Tasks/LiveTv/Channel11AsyncTask.smali',H+'->found',kan)

def lines(t):
    a,b=method(t,'public static getStaticLiveExtra('); m=t[a:b]
    m,n=re.subn(r'(    invoke-direct \{[vp]\d+, (v\d+)\}, Ljava/io/BufferedReader;-><init>\(Ljava/io/Reader;\)V)',r'    invoke-static {\2}, '+H+r'->one(Ljava/io/Reader;)Ljava/io/Reader;\n\n    move-result-object \2\n\n\1',m)
    assert n==1
    return t[:a]+m+t[b:]
again('Utils.smali',H+'->one(',lines)

# ---- sound bars in the app's colour, messages in the app's look ----
n=0
for f in glob.glob(sys.argv[1]+'/smali*/com/example/idan/**/*.smali',recursive=True):
    t=open(f,encoding='utf8').read()
    u=re.sub(r'(invoke-static \{[^}]*\}, )Lcom/example/idan/box/player/\w+;->rgbColor\(I\)I',lambda m:m.group(1)+H+'->bars(I)I',t)
    u=re.sub(r'Landroid/widget/Toast;->makeText\((Landroid/content/Context;(?:Ljava/lang/CharSequence;|I)I)\)',lambda m:H+'->toast('+m.group(1)+')',u)
    if u!=t: open(f,'w',encoding='utf8',newline='\n').write(u); n+=1
if n: print('messages and bars in',n,'files')

# ---- search opens with the keyboard; listening starts only with the microphone key ----
for f in glob.glob(A+'**/Search*Fragment.smali',recursive=True):
    t=open(f,encoding='utf8').read()
    if 'hasPermission(Ljava/lang/String;)Z' not in t or 'tvplus: quiet' in t: continue
    t=re.sub(r'(\.method private hasPermission\(Ljava/lang/String;\)Z\n    \.locals \d+\n)',r'\1\n    # tvplus: quiet\n    const/4 p1, 0x1\n\n    return p1\n',t); assert 'tvplus: quiet' in t,f
    open(f,'w',encoding='utf8',newline='\n').write(t); print('quiet',os.path.basename(f))

# ---- the new controls also over the VLC player; the players' own question in the new look ----
def vlc(s):
    a,b=method(s,'public onActivityCreated(Landroid/os/Bundle;)V'); m=s[a:b]
    i=re.search(r'->onActivityCreated\(Landroid/os/Bundle;\)V\n',m).end()
    c='\n    invoke-virtual {p0}, Lcom/example/idan/box/ui/Players/LibVLCFragment;->getActivity()Landroidx/fragment/app/FragmentActivity;\n\n    move-result-object p1\n\n    invoke-static {p1, p0}, '+H+'->player(Landroid/app/Activity;Landroidx/fragment/app/Fragment;)V\n'
    return s[:a]+m[:i]+c+m[i:]+s[b:]
again('ui/Players/LibVLCFragment.smali',H+'->player(',vlc)
for k in ('Playback','TGPlayback','TorrentPlayback','TelegramLibVLC'):
    again('ui/Players/%sFragment.smali'%k,H+'->ask(',lambda s:re.sub(r'(    invoke-virtual \{([vp]\d+)\}, Landroid/app/AlertDialog;->show\(\)V\n)',r'\1\n    invoke-static {\2}, '+H+r'->ask(Landroid/app/AlertDialog;)V\n',s))

# ---- a channel without an address closes quietly instead of taking the app down ----
def empty(s):
    V='Lcom/example/idan/box/model/Video;'
    def g(m,p,to):
        return m.group(0)+'''
    # tvplus: no address
    if-eqz %s, :tvp_none

    iget-object v0, %s, %s->videoUrl:Ljava/lang/String;

    if-nez v0, :tvp_none

    %s

    :tvp_none
'''%(p,p,V,to)
    s,n=re.subn(r'\.method static synthetic lambda\$PlayCH\w*\$\d+\(Ljava/lang/Boolean;Landroidx/fragment/app/FragmentActivity;'+V+r'\)V\n    \.locals \d+\n',lambda m:g(m,'p2','return-void'),s)
    s,k=re.subn(r'\.method public static callPlayer\(Landroid/app/Activity;'+V+r'Z+\)V\n    \.locals \d+\n',lambda m:g(m,'p1','const/4 p1, 0x0'),s)
    print('no-address guards',n,k); assert n>4 and k==2
    return s
again('Utils.smali',':tvp_none',empty)

# ---- a dead address closes the player instead of the whole app: the subtitle search had not begun yet ----
def subs(s):
    P='Lcom/example/idan/box/ui/Players/PlaybackFragment;'; T='Lcom/example/idan/box/Tasks/Subtitles/SubtitlesAsyncTask;'
    x='    iget-object v0, v8, '+P+'->subtitlesAsyncTask:'+T+'\n\n    invoke-virtual {v0}, '+T+'->getStatus()Landroid/os/AsyncTask$Status;\n\n    move-result-object v0\n\n    invoke-virtual {v0}, Landroid/os/AsyncTask$Status;->name()Ljava/lang/String;\n\n    move-result-object v0\n'
    assert s.count(x)==1
    return s.replace(x,'    # tvplus: the search may not exist\n    const-string v0, "release"\n')
again('ui/Players/PlaybackFragment.smali','# tvplus: the search may not exist',subs)

# ---- addresses that are plain numbers, and names the DNS on the web does not know ----
for f in ('Classes/FastWebapiSingleton','Classes/WebapiSingleton','presenter/MyAppGlideModule','Services/GeneralService'):
    again(f+'.smali',H+'->dns(',lambda s:re.sub(r'(    invoke-virtual \{[vp]\d+, ([vp]\d+)\}, Lokhttp3/OkHttpClient\$Builder;->dns\(Lokhttp3/Dns;\))',r'    invoke-static {\2}, '+H+r'->dns(Lokhttp3/Dns;)Lokhttp3/Dns;\n\n    move-result-object \2\n\n\1',s))

# ---- the news about a new version belong to the original app and point to its page ----
def news(s):
    i=s.index('const-string v6, "$$$$"') if '"$$$$"' in s else s.index('.method private handuleVer('); x=re.compile(r'    invoke-virtual \{[^}]*\}, Lcom/example/idan/box/ui/MainFragment;->showPopups\([^)]*\)V\n').search(s,i); assert x
    return s[:x.start()]+'    # tvplus: no news of the other app\n'+s[x.end():]
for f in ('ui/MainFragment$1.smali','Dialogs/versionCheckService.smali'): again(f,'# tvplus: no news',news)
