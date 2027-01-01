# TV-Plus · Built by Zlopii
"""What the change scripts share: finding files in the decoded app, and changing them.

The original changes with every version. What the new screens cannot live without goes through edit() and stops the build when it
no longer fits. Repairs and looks go through may(): if the place is gone, the line "SKIPPED" is printed and the build goes on.
"""
import re,sys,os,glob
A=sys.argv[1].replace('\\','/')
N=os.path.dirname(os.path.dirname(os.path.abspath(__file__))).replace('\\','/')
B=glob.glob(A+'/smali*/com/example/idan/box/Utils.smali')[0].replace('\\','/')[:-len('Utils.smali')]   # the app's own classes
I='Lcom/example/idan/box/'; H='Lcom/tvplus/ui/Hooks;'; F='Lcom/tvplus/ui/Fix;'
K=re.search(r'<style name="AppTheme\.(\w+)"',open(A+'/res/values/styles.xml',encoding='utf8').read()).group(1)   # the name the original uses for its own themes and classes
def rd(f): return open(f,encoding='utf8').read()
def wr(f,s): open(f,'w',encoding='utf8',newline='\n').write(s)
def find(name):
    """A file by its place among the classes, whichever of the class folders holds it."""
    l=glob.glob(A+'/smali*/'+glob.escape(name)); assert l,name+' is gone'
    return l[0].replace('\\','/')
def classes(sub=''): return [f.replace('\\','/') for f in glob.glob(B+sub+'**/*.smali',recursive=True)]
def edit(f,mark,fn):
    """Changes one file unless the mark is already there; afterwards it has to be."""
    if not f.startswith(A): f=B+f+'.smali'
    s=rd(f)
    if mark in s: return
    n=fn(s); assert mark in n,'%s: no place for %s'%(os.path.relpath(f,A),mark)
    wr(f,n); print('changed',os.path.relpath(f,A).replace('\\','/'),mark)
skipped=[]
def may(f,mark,fn):
    try: edit(f,mark,fn)
    except (AssertionError,ValueError,AttributeError,IndexError,OSError) as e: skipped.append(f); print('SKIPPED %s %s: %s'%(f,mark,str(e)[:160]))
def each(name,fn,files=None):
    """The same change in every class it fits; fn gives the new text."""
    n=0
    for f in files or classes():
        s=rd(f); t=fn(s)
        if t!=s: wr(f,t); n+=1
    print(name,'in',n,'files'); return n
def method(s,sig):
    a=s.index('.method '+sig); return a,s.index('.end method',a)
def head(s,sig,code):
    """Code at the beginning of a method; it may use v0 (and v1 where the method has it)."""
    a,b=method(s,sig); m=s[a:b]; i=re.search(r'\.locals \d+\n(?:\s*\.param[^\n]*\n(?:\s*\.end param\n)?)*(?:\s*\.annotation.*?\.end annotation\n)*',m,re.S).end()
    return s[:a]+m[:i]+'\n'+code+m[i:]+s[b:]
def stop(call,n='stop'):
    """Ask first; if the answer is yes the original is not run."""
    return '    %s\n\n    move-result v0\n\n    if-eqz v0, :tvp_%s\n\n    return-void\n\n    :tvp_%s\n'%(call,n,n)
