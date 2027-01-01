# TV-Plus · Built by Zlopii
"""The text of a release: which file is for which device, and what the changelog says.  Usage: notes.py [version]"""
import re,sys
sys.stdout.reconfigure(encoding='utf8')
v=sys.argv[1] if len(sys.argv)>1 else open('VERSION').read().strip()
m=re.search(r'^## %s\n(.*?)(?=^## |\Z)'%re.escape(v),open('CHANGELOG.md',encoding='utf8').read().replace('\r\n','\n'),re.S|re.M)
lite='phone-lite' if [int(x) for x in v.split('.')]>=[2,1,0] else 'phone32'
print(f'''| הקובץ | למי |
|---|---|
| **TV-Plus-tv.apk** | טלוויזיה או סטרימר · Android TV, Google TV, TV boxes |
| **TV-Plus-phone.apk** | טלפון או טאבלט · phones and tablets |
| **TV-Plus-{lite}.apk** | טלפון ישן או חלש · old and weak phones |

'''+(m.group(1).strip() if m else ''))
