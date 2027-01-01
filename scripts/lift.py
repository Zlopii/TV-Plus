# TV-Plus · Built by Zlopii
"""The converter marks every class as Java 6, which javac refuses for interfaces with code in them. Usage: lift.py in.jar out.jar"""
import sys,zipfile
i=zipfile.ZipFile(sys.argv[1]); o=zipfile.ZipFile(sys.argv[2],'w',zipfile.ZIP_DEFLATED,compresslevel=1)
for n in i.namelist():
    b=i.read(n)
    if n.endswith('.class') and b[7]<52: b=b[:7]+b'\x34'+b[8:]
    if not n.endswith('/'): o.writestr(n,b)
o.close()
