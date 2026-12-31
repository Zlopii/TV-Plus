"""Repairs mistakes of the original app, in both versions. Runs after patch.py (and phone.py), before brand.py. Safe to run more than once.
The code that is called lives in src/tv/com/tvplus/ui/Fix.java."""
import re,sys,glob,os
A=sys.argv[1]; B=A+'/smali/com/example/idan/box/'
F='Lcom/tvplus/ui/Fix;'; G='Lcom/example/idan/box/model/VodGridItem;'; V='Lcom/example/idan/box/model/Video;'
def rd(f): return open(f,encoding='utf8').read()
def edit(f,mark,fn,base=B):
    f=base+f; s=rd(f)
    if mark in s: return
    n=fn(s); assert mark in n,(f,mark)
    open(f,'w',encoding='utf8',newline='\n').write(n); print('fixed',os.path.relpath(f,A),mark)
def method(s,sig):
    a=s.index('.method '+sig); return a,s.index('.end method',a)
def head(s,sig,code):
    a,b=method(s,sig); m=s[a:b]; i=re.search(r'\.locals \d+\n',m).end()
    return s[:a]+m[:i]+'\n'+code+m[i:]+s[b:]

# ---- episodes of the same name each keep their own place; copies of an item keep their level ----
def build(s):
    a,b=method(s,'public build()'+G); m=s[a:b]
    i=re.search(r'\.locals \d+\n',m).end(); assert m.count('    return-object v29')==1
    m=m[:i]+'\n    invoke-static/range {p0 .. p0}, '+F+'->level(Lcom/example/idan/box/model/VodGridItem$VideoBuilder;)V\n'+m[i:]
    m=m.replace('    return-object v29','    invoke-static/range {v29 .. v29}, '+F+'->own('+G+')'+G+'\n\n    move-result-object v0\n\n    return-object v0')
    return s[:a]+m+s[b:]
edit('model/VodGridItem$VideoBuilder.smali',F+'->own(',build)
def copies(s):
    s,n=re.subn(r'(\.method public static MapVodGridItem(?!Timestemp)\w*\('+re.escape(G)+r'[^)]*\)'+re.escape(G)+r'\n    \.locals \d+\n)',r'\1\n    invoke-static {p0}, '+F+'->from('+G+')V\n',s)
    assert n==5,n
    return s
edit('Utils.smali',F+'->from(',copies)
def named(s):
    # the name the watched list is asked for
    s,n=re.subn(r'    iget-object (v\d+), \1, L(com/example/idan/box/model/(?:Video|VodGridItem));->title:Ljava/lang/String;\n(\s*invoke-virtual \{[^}]*\1\}, Lcom/example/idan/box/SqlLiteHelpers/WatchDBHelper;->(?:getWatchedBy_ID|DeleteItemBy_TMDB_ID)\()',
        lambda m:'    invoke-static {%s}, %s->name(L%s;)Ljava/lang/String;\n\n    move-result-object %s\n%s'%(m.group(1),F,m.group(2),m.group(1),m.group(3)),s)
    assert n>0
    return s
P=('PlaybackFragment','TGPlaybackFragment','TorrentPlaybackFragment')
for k in P+('TelegramLibVLCFragment',): edit('ui/Players/%s.smali'%k,F+'->name(',named)
edit('presenter/VodCardPresenter$VodCardViewHolder.smali',F+'->name(',named)
def where(s):
    a,b=method(s,'public inputMovieData('); m=s[a:b]
    x='    invoke-virtual {v0, v4, v2, v3, v6}, Landroid/database/sqlite/SQLiteDatabase;->update('; assert m.count(x)==1
    # p4: show, p6: name (two registers before them belong to the number)
    c='    move-object/from16 v7, p4\n\n    move-object/from16 v8, p6\n\n    invoke-static {v3, v7, v8}, '+F+'->where(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;\n\n    move-result-object v3\n\n'
    return s[:a]+m.replace(x,c+x)+s[b:]
edit('SqlLiteHelpers/WatchDBHelper.smali',F+'->where(',where)

# ---- a lost connection is not the end of the film ----
def far(s):
    a,b=method(s,'public releasePlayer()V'); m=s[a:b]
    for x,y in (('getDuration','length'),('getCurrentPosition','at')):
        m,n=re.subn(r'invoke-virtual (\{v\d+\}), Lcom/google/android/exoplayer2/SimpleExoPlayer;->%s\(\)J'%x,r'invoke-static \1, '+F+'->%s(Lcom/google/android/exoplayer2/SimpleExoPlayer;)J'%y,m); assert n==1,(x,n)
    return s[:a]+m+s[b:]
for k in P: edit('ui/Players/%s.smali'%k,F+'->length(',far)
edit('player/expoPlayerHelper.smali',F+'->error(',lambda s:head(s,'public onPlayerError(Lcom/google/android/exoplayer2/ExoPlaybackException;)V',
    '    invoke-static {p1}, '+F+'->error(Lcom/google/android/exoplayer2/ExoPlaybackException;)Z\n\n    move-result v0\n\n    if-eqz v0, :tvp_go\n\n    return-void\n\n    :tvp_go\n'))

for k in P: edit('ui/Players/%s.smali'%k,'Hooks;->gone(',lambda s:head(s,'public onDestroyView()V','    invoke-static {p0}, Lcom/tvplus/ui/Hooks;->gone(Landroidx/fragment/app/Fragment;)V\n'))

# ---- radio: a station that answers with its sound does not block, and one that hangs does not hold up the others ----
def station(s):
    a,b=method(s,'protected varargs doInBackground([%s)%s'%(V,V)); i=s.index('\n',a); R='Lcom/example/idan/box/Tasks/Radios/RadioStationsAsyncTask;'
    return s[:i]+'''
    .locals 3

    const/4 v0, 0x0

    aget-object v0, p1, v0

    iget-object v1, p0, %s->regexStr:Ljava/lang/String;

    iget v2, p0, %s->flags:I

    invoke-static {v0, v1, v2}, %s->station(%sLjava/lang/String;I)%s

    move-result-object v0

    return-object v0
'''%(R,R,F,V,V)+s[b:]
edit('Tasks/Radios/RadioStationsAsyncTask.smali',F+'->station(',station)
for k in ('ui/Players/LibVLCFragment.smali','ui/Players/PlaybackFragment.smali','Utils.smali'):
    edit(k,F+'->run(',lambda s:re.sub(r'invoke-virtual (\{\w+, \w+\}), Lcom/example/idan/box/Tasks/Radios/RadioStationsAsyncTask;->execute\(',r'invoke-static \1, '+F+'->run(Landroid/os/AsyncTask;',s))

# ---- requests share their connections ----
n=k=0
for f in glob.glob(B+'**/*.smali',recursive=True):
    s=rd(f); C='Lokhttp3/OkHttpClient;'
    t,i=re.subn(r'invoke-virtual (\{\w+\}), Lokhttp3/OkHttpClient\$Builder;->build\(\)'+C,r'invoke-static \1, '+F+'->client(Lokhttp3/OkHttpClient$Builder;)'+C,s)
    t,j=re.subn(r'new-instance (\w+), '+C+r'\n((?:\s*\n|\s*\.line \d+\n)*)\s*invoke-direct \{\1\}, '+C+r'-><init>\(\)V',r'invoke-static {}, '+F+'->plain()'+C+r'\n\n    move-result-object \1',t)
    if s!=t: open(f,'w',encoding='utf8',newline='\n').write(t); n+=i; k+=j
print('network',n,k)

# ---- a film starts sooner and stays out of the memory ----
def buffer(s):
    for a,b in (('setBufferDurationsMs(IIII)','buffer(%sIIII)'),('setTargetBufferBytes(I)','bytes(%sI)'),('setPrioritizeTimeOverSizeThresholds(Z)','time(%sZ)')):
        L='Lcom/google/android/exoplayer2/DefaultLoadControl$Builder;'
        s,n=re.subn(r'invoke-virtual(/range)? (\{[^}]*\}), '+re.escape(L+'->'+a+L),lambda m:'invoke-static%s %s, %s->%s%s'%(m.group(1) or '',m.group(2),F,b%L,L),s); assert n==1,(a,n)
    return s
edit('ui/Players/PlaybackFragment.smali',F+'->buffer(',buffer)
X='Lcom/google/android/exoplayer2/source/hls/HlsMediaSource'
edit('ui/Players/PlaybackFragment.smali',F+'->hls(',lambda s:re.sub(r'invoke-virtual (\{[^}]*\}), '+re.escape(X)+r'\$Factory;->createMediaSource\(Landroid/net/Uri;\)'+re.escape(X)+';',lambda m:'invoke-static %s, %s->hls(%s$Factory;Landroid/net/Uri;)%s;'%(m.group(1),F,X,X),s))

# ---- items without the mark "can be played" ----
n=0
for f in glob.glob(B+'**/*.smali',recursive=True):
    s=rd(f)
    t,k=re.subn(r'(iget-object (\w+), \w+, \S+->isPlay:Ljava/lang/String;\n(?:\s*\n|\s*\.line \d+\n)*\s*const-string(?:/jumbo)? (\w+), "yes"\n(?:\s*\n|\s*\.line \d+\n)*\s*invoke-virtual \{)\2, \3(\}, Ljava/lang/String;->equals\()',r'\1\3, \2\4',s)
    if k: open(f,'w',encoding='utf8',newline='\n').write(t); n+=k
print('null safe',n)

# ---- menus of the cards ----
def menu(s):
    a,b=method(s,'public synthetic lambda$onMenuItemClick$0$'); m=s[a:b]; i=m.index('\n')
    H='Lcom/example/idan/box/presenter/VodCardPresenter$VodCardViewHolder;'
    s=s[:a]+m[:i]+'''
    .locals 2

    iget-object v0, p0, %s->mFragmentActivity:Landroidx/fragment/app/FragmentActivity;

    iget-object v1, p0, %s->mVideo:%s

    invoke-static {p1, v0, v1}, %s->delete(Landroid/view/MenuItem;Landroidx/fragment/app/FragmentActivity;%s)V

    return-void
'''%(H,H,G,F,G)+s[b:]
    x='->getItem(Landroid/app/Activity;Ljava/lang/String;)Ljava/util/ArrayList;\n\n    move-result-object p1\n'; assert s.count(x)==2
    n=[0]
    def none(m): n[0]+=1; return m.group(0)+'\n    if-nez p1, :tvp_there%d\n\n    return-void\n\n    :tvp_there%d\n'%(n[0],n[0])
    return re.sub(re.escape(x),none,s)
edit('presenter/VodCardPresenter$VodCardViewHolder.smali',F+'->delete(',menu)
edit('Utils.smali',F+'->unfav(',lambda s:head(s,'public static removeVideoFromFav(Landroidx/fragment/app/Fragment;Ljava/lang/Object;)V','    invoke-static {p1}, '+F+'->unfav(Ljava/lang/Object;)V\n'))

# ---- windows: first OK, BACK, language ----
n=0
for f in glob.glob(B+'**/*.smali',recursive=True):
    s=rd(f)
    t=re.sub(r'invoke-virtual (\{\w+\}), Landroid/app/AlertDialog\$Builder;->show\(\)Landroid/app/AlertDialog;','invoke-static \\1, '+F+'->show(Landroid/app/AlertDialog$Builder;)Landroid/app/AlertDialog;',s)
    t=re.sub(r'invoke-virtual (\{\w+\}), Landroid/app/(?:Alert|Progress)Dialog;->show\(\)V','invoke-static \\1, '+F+'->show(Landroid/app/AlertDialog;)V',t)
    if s!=t: open(f,'w',encoding='utf8',newline='\n').write(t); n+=1
print('windows in',n,'files')
edit('Utils.smali',F+'->cancelled(',lambda s:head(s,'static synthetic lambda$ShowPasswordDialog$4(','    invoke-static {}, '+F+'->cancelled()V\n'))
def prefs(s):
    a=re.search(r'\.method (public synthetic lambda\$onPreferenceTreeClick\$3\$\S+)',s).group(1)
    s=head(s,a,'    invoke-static {p1}, '+F+'->quiet(Ljava/lang/String;)Z\n\n    move-result v0\n\n    if-eqz v0, :tvp_said\n\n    return-void\n\n    :tvp_said\n')
    return head(s,'public onPreferenceTreeClick(Landroidx/preference/Preference;)Z','    invoke-static {p0, p1}, '+F+'->again(Landroidx/preference/PreferenceFragment;Landroidx/preference/Preference;)Z\n\n    move-result v0\n\n    if-eqz v0, :tvp_first\n\n    const/4 v0, 0x1\n\n    return v0\n\n    :tvp_first\n')
edit('ui/SettingsFragment$PrefFragment.smali',F+'->again(',prefs)
edit('ui/SettingsActivity.smali',F+'->back(',lambda s:s.rstrip()+'''

.method public onBackPressed()V
    .locals 1

    invoke-static {p0}, %s->back(Landroid/app/Activity;)Z

    move-result v0

    if-nez v0, :tvp_done

    invoke-super {p0}, Landroid/app/Activity;->onBackPressed()V

    :tvp_done
    return-void
.end method
'''%F)

# ---- the guide is refreshed only while the page is there ----
M='Lcom/example/idan/box/ui/MainFragment'
edit('ui/MainFragment$UpdateEpgTask$1.smali',F+'->here(',lambda s:head(s,'public run()V','    iget-object v0, p0, '+M+'$UpdateEpgTask$1;->this$1:'+M+'$UpdateEpgTask;\n\n    iget-object v0, v0, '+M+'$UpdateEpgTask;->this$0:'+M+';\n\n    invoke-static {v0}, '+F+'->here(Landroidx/fragment/app/Fragment;)Z\n\n    move-result v0\n\n    if-nez v0, :tvp_here\n\n    return-void\n\n    :tvp_here\n'))

# ---- nothing here records: no microphone question, and the old sound bars that listened stay off. Files: only one question, and none from Android 11 on ----
def deaf(s):
    a,b=method(s,'public setAudioSessionId(I)V'); m=s[a:b]; i=re.search(r'\.locals \d+\n',m).end()
    return s[:a]+m[:i]+'\n    # tvplus: deaf\n    return-void\n'+m[i:]+s[b:]
f=glob.glob(A+'/smali*/com/gauravk/audiovisualizer/base/BaseVisualizer.smali')[0]
edit(f,'# tvplus: deaf',deaf,'')
edit('/AndroidManifest.xml','<!-- tvplus: silent -->',lambda s:re.sub(r'\s*<uses-permission android:name="android.permission.RECORD_AUDIO"/>','',s).replace('</manifest>','<!-- tvplus: silent --></manifest>'),A)
def ask(s):
    a,b=method(s,'public onStart()V'); m=s[a:b]
    m=m.replace('"android.permission.RECORD_AUDIO"','"android.permission.WRITE_EXTERNAL_STORAGE"')
    m=re.sub(r'(    if-lt v0, v2, (:cond_\d+)\n\n)(    const-string v0, "android.permission.WRITE)',r'\1    # tvplus: ask\n    const/16 v2, 0x1e\n\n    if-ge v0, v2, \2\n\n\3',m)
    return s[:a]+m+s[b:]
edit('ui/MainFragment.smali','# tvplus: ask',ask)

# ---- settings: the choice that is in use is marked, and what has no effect any more is gone ----
def settings(s):
    s=s.replace('android:key="Favorite_pos" android:defaultValue="3"','android:key="Favorite_pos" android:defaultValue="שורה 3"')
    s=re.sub(r'android:defaultValue="50 M[Bb]"','android:defaultValue="50 מגה"',s)
    # the size of the tiles is given by the design now; the code still looks for the entry, so it is only hidden
    s,n=re.subn(r'<PreferenceCategory (android:title="@string/Tile_size")',r'<PreferenceCategory app:isPreferenceVisible="false" \1',s); assert n==1
    if 'xmlns:app=' not in s: s=re.sub(r'(<PreferenceScreen)',r'\1 xmlns:app="http://schemas.android.com/apk/res-auto"',s,count=1)
    assert '50 מגה' in s and 'שורה 3' in s
    # one name for two different choices
    return s.replace('android:entries="@array/tmdb_source" android:title="@string/pref_key_TMDB_in_search"','android:entries="@array/tmdb_source" android:title="איפה לחפש סרטים וסדרות"').replace('android:entries="@array/tmdb_type" android:title="@string/pref_key_TMDB_in_search"','android:entries="@array/tmdb_type" android:title="סדר הרשימות"')
for f in glob.glob(A+'/res/xml*/settings.xml'): edit(f,'50 מגה',settings,'')
TEXT={'action_save':'⭐שמירה','action_remove':'🗑️הסרה','preferance':'הגדרות TV-Plus','password_dialog_title':'סיסמה','password_dialog_old_hint':'הסיסמה הנוכחית (בהתחלה 1234)','password_dialog_new_password_hint':'סיסמה (בהתחלה 1234)','EXTERNAL_APPLICATIONS_CATEGORY':'אפליקציות מותקנות',
      'pref_TMDB_in_search_settings_title':'סרטים וסדרות','preference_ask_adult_password_channel':'לבקש סיסמה בכל ערוץ מסונן'}
for v in ('values','values-iw'):
    f=A+'/res/%s/strings.xml'%v; s=rd(f); t=s
    for k,x in TEXT.items(): t=re.sub(r'(<string name="%s">)[^<]*'%k,lambda m:m.group(1)+x,t)
    t=t.replace('אפלקצ','אפליקצ').replace('בלחיצה על הכפתור הבנתי','בלחיצה על הכפתור אוקיי').replace('. .אם','. אם').replace(' ,',', ').replace(',  ',', ')
    if t!=s: open(f,'w',encoding='utf8',newline='\n').write(t); print('texts',v)
edit('Tasks/LiveTv/Channel9AsyncTask.smali',F+'->nap(',lambda s:s.replace('Landroid/os/SystemClock;->sleep(J)V',F+'->nap(J)V'))
W='Lcom/example/idan/box/Classes/WebapiSingleton;->clear'
def clean(s):
    a,b=method(s,'public releasePlayer()V'); m=s[a:b]
    m,n=re.subn(r'invoke-static \{\}, '+re.escape(W)+r'CookieJar\(\)V\s+(?:\.line \d+\s+)?invoke-static \{\}, '+re.escape(W)+r'Headers\(\)V\s+(?:\.line \d+\s+)?invoke-static \{\}, '+re.escape(W)+r'BasicToken\(\)V','invoke-static/range {p0 .. p0}, '+F+'->clean(Ljava/lang/Object;)V',m); assert n==1
    return s[:a]+m+s[b:]
edit('ui/Players/PlaybackFragment.smali',F+'->clean(',clean)
