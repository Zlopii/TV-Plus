# TV-Plus · Built by Zlopii
"""Draws the TV-Plus art: one television switched on in a dark room, a plus on its screen.  Usage: python art/icon.py"""
import os
from PIL import Image,ImageDraw,ImageFilter,ImageFont,ImageChops
D=os.path.dirname(os.path.abspath(__file__)); Q=3
BG,EDGE,BODY,LIGHT,INK,PAPER=(14,16,17),(74,80,85),(38,42,45),(255,203,69),(14,16,17),(248,246,241)
def tv(w,glow=False):
    """The set on its own, transparent around it. w = width of the set."""
    W=int(w*Q); s=W/500; H=int(400*s); im=Image.new('RGBA',(W,H),(0,0,0,0)); d=ImageDraw.Draw(im); r=lambda *a:[int(v*s) for v in a]
    for x,k in ((118,-1),(382,1)): d.polygon([(int((x-15)*s),int(318*s)),(int((x+15)*s),int(318*s)),(int((x+k*26+9)*s),int(392*s)),(int((x+k*26-9)*s),int(392*s))],fill=EDGE)
    d.rounded_rectangle(r(0,0,499,336),int(46*s),fill=EDGE); d.rounded_rectangle(r(7,7,492,329),int(40*s),fill=BODY)
    d.rounded_rectangle(r(26,26,473,310),int(24*s),fill=LIGHT)
    # light falls off a little towards the lower corner
    sh=Image.new('L',im.size,0); ImageDraw.Draw(sh).polygon([(int(473*s),int(26*s)),(int(473*s),int(310*s)),(int(190*s),int(310*s))],fill=20)
    m=Image.new('L',im.size,0); ImageDraw.Draw(m).rounded_rectangle(r(26,26,473,310),int(24*s),fill=255)
    im.paste((180,110,0,255),(0,0),ImageChops.multiply(sh,m)); d=ImageDraw.Draw(im)
    cx,cy,a,b=249.5,168,86,23
    d.rounded_rectangle(r(cx-a,cy-b,cx+a,cy+b),int(9*s),fill=INK); d.rounded_rectangle(r(cx-b,cy-a,cx+b,cy+a),int(9*s),fill=INK)
    return im
def room(w,h,x,y,tw,floor):
    """Dark room with the set standing on the floor line."""
    W,H=w*Q,h*Q; im=Image.new('RGB',(W,H),BG); d=ImageDraw.Draw(im); d.rectangle([0,int(floor*Q),W,H],fill=(19,21,23))
    def light(shape,blur,color,a):
        global _; m=Image.new('L',(W//4,H//4),0); shape(ImageDraw.Draw(m),Q/4); m=m.filter(ImageFilter.GaussianBlur(blur*Q/4)).resize((W,H),Image.BICUBIC).point(lambda v:int(v*a)); return color,m
    th=tw*336/500
    wall=light(lambda g,k:g.rounded_rectangle([(x-tw*.05)*k,(y-tw*.05)*k,(x+tw*1.05)*k,(y+th*1.05)*k],10,fill=255),tw*.20,LIGHT,.30)
    cut=Image.new('L',(W,H),0); ImageDraw.Draw(cut).rectangle([0,0,W,int(floor*Q)],fill=255); im.paste(wall[0],(0,0),ImageChops.multiply(wall[1],cut))
    pool=light(lambda g,k:g.polygon([((x+tw*.06)*k,floor*k),((x+tw*.94)*k,floor*k),((x+tw*1.42)*k,h*1.15*k),((x-tw*.42)*k,h*1.15*k)],fill=255),tw*.05,LIGHT,.42)
    fade=Image.linear_gradient('L').transpose(Image.FLIP_TOP_BOTTOM).resize((W,H-int(floor*Q))); f=Image.new('L',(W,H),0); f.paste(fade,(0,int(floor*Q)))
    im.paste(pool[0],(0,0),ImageChops.multiply(pool[1],f))
    t=tv(tw); im.paste(t,(int(x*Q),int(y*Q)),t); return im
def write(im,x,base,size,text='TV-Plus'):
    f=ImageFont.truetype(D+'/ui800.ttf',int(size*Q)); d=ImageDraw.Draw(im); cx=x*Q
    for c in text: d.text((cx,base*Q),c,font=f,fill=PAPER,anchor='ls'); cx+=f.getlength(c)-size*Q*.03
    return cx/Q
def save(im,w,h,n): im.resize((w,h),Image.LANCZOS).save(D+'/'+n,optimize=True); print(n)
def stand(tw): return tw*392/500
tw=390; fl=392; b=room(960,540,506,fl-stand(tw),tw,fl); write(b,60,300,104); save(b,960,540,'banner.png')
tw=380; fl=418; save(room(512,512,66,fl-stand(tw),tw,fl),512,512,'square.png')
m=Image.new('RGBA',(600*Q,620*Q),(0,0,0,0)); t=tv(560); m.paste(t,(20*Q,(620*Q-t.height)//2)); save(m,600,620,'mark.png')
tw=440; fl=372; b=room(1600,520,1010,fl-stand(tw),tw,fl); write(b,130,292,168); save(b,1600,520,'cover.png')
# one-colour sign for the notification: the outline with the plus
s=Image.new('L',(288,288),0); d=ImageDraw.Draw(s); d.rounded_rectangle([18,46,270,216],30,fill=255); d.rounded_rectangle([38,66,250,196],14,fill=0)
d.rounded_rectangle([104,120,184,142],5,fill=255); d.rounded_rectangle([133,91,155,171],5,fill=255); d.polygon([(76,214),(98,214),(84,250),(66,250)],fill=255); d.polygon([(190,214),(212,214),(222,250),(204,250)],fill=255)
o=Image.new('RGBA',(288,288),(255,255,255,0)); o.putalpha(s); save(o,96,96,'sign.png')
