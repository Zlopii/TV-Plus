# TV-Plus · Built by Zlopii
"""Writes R.java constants from the app's own resource table."""
import re,sys
d={}
for t,n,i in re.findall(r'type="(string|id|drawable|layout)" name="([^"]+)" id="(0x[0-9a-f]+)"',open(sys.argv[1],encoding='utf8').read()):
    d.setdefault(t,[]).append((re.sub(r'\W','_',n),i))
o='package com.tvplus.gen;\npublic final class R {\n'+''.join(' public static final class %s {\n%s }\n'%(t,''.join('  public static final int %s = %s;\n'%x for x in l)) for t,l in d.items())+'}\n'
import os;os.makedirs(sys.argv[2],exist_ok=True);open(sys.argv[2]+'/R.java','w').write(o)
