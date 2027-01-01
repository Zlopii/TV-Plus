# TV-Plus · Built by Zlopii
"""The robot's second job: the files that the app reads every day, so that it only has to ask this repository.

Usage: data.py <folder> [older guide files, oldest first]
The folder holds what was published last (branch "data"); it is brought up to date in place:
  channels.json   the channels and radio stations
  addons.json     the sources that the search asks
  guide.zip       today's and tomorrow's programmes
  past/<channel>.json   what ran in the last eight days: [start, end, name, description]
  state.json      when each of them was last fetched
Needs ORIGINAL_NEWS, ORIGINAL_ADDONS and ORIGINAL_GUIDE (addresses). A file that is broken, empty or much smaller than the last one
is never published: the last good one stays. Prints stale=true once one of them has not been renewed for a day and a half.
"""
import io,json,os,re,sys,time,urllib.parse,urllib.request,zipfile
DAYS=8; NOW=int(time.time()); OUT=sys.argv[1]
GUIDE='tv-guide'   # what a channel's guide name begins with; the app compares these nine characters, slash included
say=lambda *a:print(*a,file=sys.stderr)
plain=lambda s:re.sub(r'[^a-z0-9]|hd','',s[s.find('/')+1:].lower())   # the app does the same (Fix.plain)
def load(u):
    for n in range(3):
        try:
            with urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'Mozilla/5.0'}),timeout=40) as r: return r.read()
        except Exception as e: last=type(e).__name__; time.sleep(4*n+2)
    raise OSError('no answer: '+last)
def read(b):
    """JSON the way a person types it: a comma too many is no reason to lose a day."""
    s=b.decode('utf-8-sig')
    try: return json.loads(s,strict=False)
    except ValueError: return json.loads(re.sub(r',(\s*[}\]])',r'\1',s),strict=False)
def old(name,other):
    try: return json.load(open(OUT+'/'+name,encoding='utf8'))
    except (OSError,ValueError): return other
def write(name,o):
    f=OUT+'/'+name; os.makedirs(os.path.dirname(f),exist_ok=True)
    with open(f+'.new','w',encoding='utf8',newline='\n') as x: json.dump(o,x,ensure_ascii=False,separators=(',',':'))
    os.replace(f+'.new',f)
def need(ok,what):
    if not ok: raise ValueError(what)
def texts(o,fn):
    if isinstance(o,dict): return {k:texts(v,fn) for k,v in o.items()}
    if isinstance(o,list): return [texts(v,fn) for v in o]
    return fn(o) if isinstance(o,str) else o
def names():
    """Words of the sources' own addresses; none of them belongs in what is published here."""
    return {w.lower() for k in ('ORIGINAL_NEWS','ORIGINAL_ADDONS','ORIGINAL_GUIDE') for w in urllib.parse.urlparse(os.environ[k]).path.split('/')[1:3] if len(w)>4}
def clean(o):
    bad=re.compile('|'.join(map(re.escape,names())),re.I); o=texts(o,lambda s:bad.sub('',s)); need(not bad.search(json.dumps(o,ensure_ascii=False)),'a name was left'); return o

def whole(o,base,deep=3):
    """Parts of the list may lie in files of their own, named "$ref_<file>"."""
    if isinstance(o,list): return [whole(v,base,deep) for v in o]
    if not isinstance(o,dict): return o
    for k,v in o.items():
        if isinstance(v,str) and v.startswith('$ref_') and deep:
            u=urllib.parse.urljoin(base,v[5:]); p=whole(read(load(u)),u,deep-1); o[k]=p[k] if isinstance(p,dict) and k in p else p
        else: o[k]=whole(v,base,deep)
    return o
def channels():
    j=whole(read(load(os.environ['ORIGINAL_NEWS'])),os.environ['ORIGINAL_NEWS']); live=j['live']
    # messages and version numbers of another app say nothing here; neither do its users
    u=j['update']; u['new_version_message']=''
    for s in u['servers'].values():
        for k in s: s[k]='0' if k.endswith('Version') else ''
    j['system_message']={'time-date':'','message':''}; j['groupers']={'users':[],'xusers':[]}
    own=names()
    def epg(o):
        for v in o.values() if isinstance(o,dict) else o:
            if isinstance(v,(dict,list)): epg(v)
        if isinstance(o,dict) and isinstance(o.get('epg'),str) and o['epg'].split('/')[0].lower() in own: o['epg']=GUIDE+'/'+o['epg'].split('/',1)[1]
    epg(j); j=clean(j); was=old('channels.json',{})
    for k in ('live','radio_channels'):
        n=sum(1 for v in (live.values() if k=='live' else j[k]) if v.get('stream') or v.get('url') or v.get('videoUrl') or len(v)>2)
        need(n>=8 and n>=.6*len(was.get(k,())),f'only {n} in {k}')
    need(sum(str(v.get('epg','')).startswith(GUIDE+'/') for v in j['live'].values())>=5,'the guide names have changed')
    write('channels.json',j); return f"{len(j['live'])} channels, {len(j['radio_channels'])} stations"

def personal(link):
    """A link that carries somebody's account: it is not ours to hand on."""
    return any(re.fullmatch(r'(?=.*\d)(?=.*[A-Za-z])[\w+=.~-]{20,}',p) for p in urllib.parse.unquote(urllib.parse.urlparse(link).path).split('/'))
def addons():
    j=read(load(os.environ['ORIGINAL_ADDONS'])); (root,kinds),=j.items()
    for k in kinds: kinds[k]=[x for x in kinds[k] if x.get('use') and not personal(x['link'])]
    n=sum(map(len,kinds.values())); need(n>=5,f'only {n} sources'); write('addons.json',clean(j)); return f'{n} sources'

def guide(b):
    """Returns the programmes of each channel, and keeps those that are over."""
    with zipfile.ZipFile(io.BytesIO(b)) as z: j=read(z.read(z.namelist()[0]))
    good={k:[p for p in v if isinstance(p,dict) and p.get('name') and 0<p.get('start',0)<p.get('end',0)] for k,v in j.items() if isinstance(v,list)}
    need(len(good)>=10 and sum(map(len,good.values()))>=400,f'guide with {len(good)} channels'); return clean(good)
def keep(j):
    os.makedirs(OUT+'/past',exist_ok=True)
    for k,v in j.items():
        if not v or re.match(r'glz|gly|kan/|radio|eco',k): continue   # radio has no archive
        f='past/'+plain(k)+'.json'; first=min(p['start'] for p in v)
        l=[p for p in old(f,[]) if p[0]<first and p[1]>NOW-DAYS*86400]
        l+=[[p['start'],p['end'],p['name'],(p.get('description') or '')[:200]] for p in v if p['end']>NOW-DAYS*86400]
        write(f,sorted(l))
    for n in os.listdir(OUT+'/past'):   # a channel that is gone
        l=old('past/'+n,[])
        if not l or max(p[1] for p in l)<NOW-DAYS*86400: os.remove(OUT+'/past/'+n)
def today():
    j=guide(load(os.environ['ORIGINAL_GUIDE'])); need(max(p['end'] for v in j.values() for p in v)>NOW+3*3600,'the guide is an old one'); keep(j)
    o=io.BytesIO()
    with zipfile.ZipFile(o,'w') as z:
        i=zipfile.ZipInfo('guide.json',(2020,1,1,0,0,0)); i.compress_type=zipfile.ZIP_DEFLATED; z.writestr(i,json.dumps(j,ensure_ascii=False,separators=(',',':')).encode())
    open(OUT+'/guide.zip','wb').write(o.getvalue()); return f'{len(j)} channels, {sum(map(len,j.values()))} programmes'

def main():
    os.makedirs(OUT,exist_ok=True)
    for f in sys.argv[2:]: keep(guide(open(f,'rb').read()))
    state=old('state.json',{})
    for name,fn in (('channels',channels),('addons',addons),('guide',today)):
        try: say(name+':',fn()); state[name]=NOW
        except Exception as e: say(f'{name}: kept the last one ({type(e).__name__}: {str(e)[:120]})' if isinstance(e,(ValueError,OSError)) else f'{name}: kept the last one ({type(e).__name__})')
    write('state.json',state)
    late=[k for k in ('channels','addons','guide') if NOW-state.get(k,0)>36*3600]
    print('stale='+str(bool(late)).lower()); print('late='+' '.join(late)); print('ready='+str(all(os.path.exists(OUT+'/'+f) for f in ('channels.json','addons.json','guide.zip'))).lower())
main()
