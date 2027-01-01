# TV-Plus · Built by Zlopii
"""Gives the screens that stay original (dialogs, menus, settings, logins, music) the new look. Safe to run more than once."""
from common import *
import colorsys,shutil
R=A+'/res/'
X='<?xml version="1.0" encoding="utf-8"?>\n'; NS='xmlns:android="http://schemas.android.com/apk/res/android"'
BG,PANEL,HI,INK,ACC,DARK='#ff0e1011','#ff1a1d1f','#ff2b2f32','#fff8f6f1','#ffffcb45','#ff111314'
def put(f,s):
    os.makedirs(os.path.dirname(R+f),exist_ok=True)
    if os.path.exists(R+f) and rd(R+f)==s: return
    wr(R+f,s); print('restyled',f)
for w in (400,600,700):
    if not os.path.exists(R+'font/tvp%d.ttf'%w): os.makedirs(R+'font',exist_ok=True); shutil.copy(N+'/assets/tvplus/ui%d.ttf'%w,R+'font/tvp%d.ttf'%w)

# ---- one palette: blue, teal, purple and pink become charcoal or butter yellow, wherever they are ----
KEEP=re.compile('abc_|exo_|notification|material_grey|av_')
def colour(h):
    """New value for a colour (6 digits) or None: dark and cool becomes charcoal, bright and cool becomes the accent."""
    r,g,b=[int(h[i:i+2],16)/255 for i in (0,2,4)]; hue,sat,val=colorsys.rgb_to_hsv(r,g,b)
    if sat<.2 or val<.04 or not .38<hue<.95: return None
    if val<.5: return BG[3:] if val<.1 else PANEL[3:] if val<.2 else HI[3:]
    return 'dedbd5' if sat<.35 else ACC[3:]
def paint(s):
    def f(m):
        h=m.group(1); n=colour(h[-6:]); return '#'+h[:-6]+n if n else m.group(0)
    return re.sub(r'#([0-9a-fA-F]{8}|[0-9a-fA-F]{6})\b',f,s)
for f in glob.glob(R+'drawable*/*.xml')+glob.glob(R+'layout*/*.xml')+glob.glob(R+'color*/*.xml')+[R+'values/styles.xml',R+'values/colors.xml']:
    f=f.replace('\\','/'); s=rd(f)
    if f.endswith('values/colors.xml'): t=re.sub(r'<color name="([^"]*)">[^<]*',lambda m:m.group(0) if KEEP.match(m.group(1)) else paint(m.group(0)),s)
    elif os.path.basename(f).startswith('exo_'): continue
    else: t=re.sub(r'#(88|44)(03ae3c|3aa76d|41ba7a)',r'#\1ffcb45',paint(s)).replace('"#ffff00"','"'+ACC+'"')
    if t!=s: wr(f,t); print('painted',f[len(R):])
# the same in the code: colours of the drawn screens are 64 bit numbers, those of plain views 32 bit ones
def code(s):
    def wide(m):
        n=colour(m.group(3)); return m.group(1)+m.group(2)+n+'L' if n else m.group(0)
    s=re.sub(r'(const-wide(?:/\w+)? \w+, 0x)(ff|cc|99)([0-9a-f]{6})L',wide,s)
    def int32(m):
        v='%08x'%(int(m.group(2),16)&0xffffffff)
        if v[2:] not in ('16d6cf','00dce6','080b12','111827','182234'): return m.group(0)
        x=int(v[:2]+colour(v[2:]),16); return m.group(1)+(hex(x) if x<1<<31 else '-'+hex((1<<32)-x))
    return re.sub(r'(const \w+, )(-?0x[0-9a-f]+)\b(?=\n|\s)',int32,s)
# ordinary views and drawings in the code: any number that is a cool colour, unless it is a decimal number (3a-47, ba-c7), a resource (7f) or a choice of the viewer's
def plain(s):
    if 'Landroidx/compose' in s or not re.search('GradientDrawable|setTextColor|setBackgroundColor|Paint;->setColor|ColorDrawable|ColorStateList|setColorFilter',s): return s
    def f(m):
        v='%08x'%(int(m.group(2),16)&0xffffffff); a=int(v[:2],16)
        if a<0x11 or a==0x7f or 0x3a<=a<=0x47 or 0xba<=a<=0xc7 or not colour(v[2:]): return m.group(0)
        x=int(v[:2]+colour(v[2:]),16); return m.group(1)+(hex(x) if x<1<<31 else '-'+hex((1<<32)-x))
    return re.sub(r'(const \w+, )(-?0x[0-9a-f]+)\b(?=\n|\s)',f,s)
each('colours',code)
each('colours of views',plain,[f for f in classes() if 'SubtitleTrackStyle' not in f])
# cards without a picture show two letters on a colour of chance: charcoal for all
may('tv/app/'+K+'Images$InitialsPlaceholderDrawable','# tvplus: charcoal',lambda s:s.replace('0x3ef5c28f','0x3d75c28f    # tvplus: charcoal',1).replace('0x3eae147b','0x3e3851ec',1).replace('rem-int/lit16 p1, p1, 0x168','const/16 p1, 0xc8'))

def shape(fill,r,stroke=''): return '<shape %s android:shape="rectangle"><solid android:color="'+fill+'"/><corners android:radius="'+r+'"/>'+stroke+'</shape>'
def root(s): return X+s.replace('%s',NS,1)+'\n'
def inner(s): return s.replace('%s ','',1)
LINE='<stroke android:width="1dp" android:color="#26ffffff"/>'
panel=X+'<inset %s android:insetLeft="16dp" android:insetRight="16dp" android:insetTop="16dp" android:insetBottom="16dp">%s</inset>\n'%(NS,inner(shape(PANEL,'16dp',LINE)))
put('drawable/tvp_dialog.xml',panel)
put('drawable/tvp_popup.xml',root(shape(PANEL,'12dp',LINE)))
put('drawable/tvp_item.xml',X+'<selector %s><item android:state_pressed="true">%s</item><item>%s</item></selector>\n'%(NS,inner(shape('#59ffffff','8dp')),inner(shape('#38ffffff','8dp'))))
put('drawable/tvp_btn.xml',X+'<inset %s android:insetLeft="4dp" android:insetRight="4dp" android:insetTop="4dp" android:insetBottom="4dp"><selector><item android:state_focused="true">%s</item><item android:state_pressed="true">%s</item><item>%s</item></selector></inset>\n'%(NS,inner(shape(INK,'24dp')),inner(shape(INK,'24dp')),inner(shape('#00ffffff','24dp'))))
put('color/tvp_btn_text.xml',X+'<selector %s><item android:state_focused="true" android:color="%s"/><item android:state_pressed="true" android:color="%s"/><item android:color="%s"/></selector>\n'%(NS,DARK,DARK,INK))
# glass panels of the original become plain ones: no transparency to draw twice on a slow box
OWN={K.lower()+'_dialog_background':panel,'popup_glass_background':root(shape(PANEL,'12dp',LINE)),'popup_glass_selector':root(shape('#38ffffff','8dp')),
     'settings_panel_glass':root(shape(PANEL,'16dp',LINE)),'bg_gradient':root(shape(BG,'0dp')),
     'dialog_item_background':X+'<selector %s><item android:state_focused="true">%s</item><item android:drawable="@android:color/transparent"/></selector>\n'%(NS,inner(shape('#38ffffff','8dp')))}
for k,v in OWN.items():
    if os.path.exists(R+'drawable/%s.xml'%k): put('drawable/%s.xml'%k,v)

c=rd(R+'values/colors.xml')
for k,v in dict(default_background=BG,details_bg_dark=BG,mb_background=BG,mb_surface=PANEL,mb_surface_elevated=HI,icon_background='#00000000',icon_alt_background='#00000000',fastlane_background=PANEL,selected_background=PANEL,selected_background2=HI,colorAccent=ACC,colorPrimary=PANEL,colorPrimaryDark=BG,
        dialog_bg_color=PANEL,dialog_text_color=INK,mb_gold=ACC,mb_primary=ACC,av_dark_blue=ACC,av_deep_orange=ACC,av_green=ACC,av_light_blue=ACC,av_orange=ACC,av_red=ACC,av_yellow=INK,material_deep_teal_200=ACC,material_deep_teal_500=ACC,preference_fallback_accent_color=ACC,
        highlighted_text_material_dark='#66ffcb45',highlighted_text_material_light='#66ffcb45',button_material_dark=HI).items():
    c=re.sub(r'(<color name="%s">)[^<]*'%k,lambda m:m.group(1)+v,c)
put('values/colors.xml',c)

s=rd(R+'values/styles.xml')
for a,b in (('sans-serif-light',700),('sans-serif-medium',700),('sans-serif-condensed-light',400),('sans-serif-condensed',600),('sans-serif-regular',400),('sans-serif',400)):
    s=s.replace('<item name="android:fontFamily">%s</item>'%a,'<item name="android:fontFamily">@font/tvp%d</item>'%b)
def style(name,items,must=False):
    global s
    if '<style name="%s"'%name not in s: assert not must,name; print('SKIPPED style',name); return
    i=s.index('<style name="%s"'%name); e=s.index('>',i)
    if s[e-1]=='/': s=s[:e-1].rstrip()+'>\n    </style>'+s[e+1:]
    j=s.index('</style>',i); b=s[i:j]
    for k,v in items.items():
        it='<item name="%s">%s</item>'%(k,v); b,n=re.subn(r'<item name="%s">[^<]*</item>'%re.escape(k),lambda m:it,b)
        if not n: b=b.rstrip()+'\n        '+it+'\n    '
    s=s[:i]+b+s[j:]
# the theme of the main screen, whatever it is called in this version
m=re.search(r'<activity [^>]*android:name="com\.example\.idan\.box\.ui\.MainActivity"[^>]*>',rd(A+'/AndroidManifest.xml')).group(0); THEME=re.search(r'android:theme="@style/([^"]*)"',m).group(1)
if THEME=='TvpOpen': THEME=re.search(r'<style name="TvpOpen" parent="@style/([^"]*)"',s).group(1)
style(THEME,{'android:windowBackground':'@color/default_background','android:colorBackground':'@color/default_background','android:alertDialogTheme':'@style/TvpDialog','android:colorAccent':ACC,'android:colorControlHighlight':'#40ffffff','android:fontFamily':'@font/tvp400'},True)
for k in ('Theme.%s.AlertDialog'%K,'Theme.%s.Dialog'%K,'ThemeOverlay.%s.AlertDialog'%K):
    style(k,{'android:windowBackground':'@drawable/tvp_dialog','android:textColorPrimary':INK,'android:colorAccent':ACC,'android:colorControlHighlight':'#40ffffff','android:buttonBarButtonStyle':'@style/TvpDialogButton','android:windowTitleStyle':'@style/TvpDialogTitle','android:listChoiceBackgroundIndicator':'@drawable/tvp_item'})
style('AppTheme.'+K,{'android:background':'@null','android:colorPrimary':PANEL,'android:colorAccent':ACC})
style('MyPopupMenu',{'android:popupBackground':'@drawable/tvp_popup','android:listChoiceBackgroundIndicator':'@drawable/tvp_item','android:popupMenuStyle':'@style/TvpPopup'})
s=re.sub(r' *<style name="(TvpPopup|TvpDialog|TvpDialogButton|TvpDialogTitle|TvpOpen)".*?</style>\n','',s,flags=re.S)
s=s.replace('</resources>','''    <style name="TvpPopup" parent="@android:style/Widget.Material.PopupMenu">
        <item name="android:popupBackground">@drawable/tvp_popup</item>
    </style>
    <style name="TvpDialog" parent="@android:style/Theme.Material.Dialog.Alert">
        <item name="android:windowBackground">@drawable/tvp_dialog</item>
        <item name="android:colorAccent">%s</item>
        <item name="android:textColorPrimary">%s</item>
        <item name="android:textColorAlertDialogListItem">%s</item>
        <item name="android:colorControlHighlight">#40ffffff</item>
        <item name="android:listChoiceBackgroundIndicator">@drawable/tvp_item</item>
        <item name="android:buttonBarButtonStyle">@style/TvpDialogButton</item>
        <item name="android:windowTitleStyle">@style/TvpDialogTitle</item>
    </style>
    <style name="TvpDialogButton" parent="@android:style/Widget.Material.Button.Borderless">
        <item name="android:background">@drawable/tvp_btn</item>
        <item name="android:textColor">@color/tvp_btn_text</item>
        <item name="android:fontFamily">@font/tvp700</item>
        <item name="android:textAllCaps">false</item>
        <item name="android:minHeight">48.0dp</item>
        <item name="android:minWidth">72.0dp</item>
        <item name="android:paddingStart">18.0dp</item>
        <item name="android:paddingEnd">18.0dp</item>
    </style>
    <style name="TvpDialogTitle" parent="@android:style/TextAppearance.Material.DialogWindowTitle">
        <item name="android:textColor">%s</item>
        <item name="android:textSize">20.0sp</item>
        <item name="android:fontFamily">@font/tvp700</item>
        <item name="android:textAlignment">viewStart</item>
    </style>
    <style name="TvpOpen" parent="@style/%s">
        <item name="android:windowBackground">@drawable/tvp_open</item>
    </style>
</resources>'''%(ACC,INK,INK,INK,THEME))
put('values/styles.xml',s)
# the opening screen: the icon on the background colour, drawn by the system before the app runs; home fades in over it
put('drawable/tvp_open.xml',X+'<layer-list %s><item android:drawable="@color/default_background"/><item android:width="150dp" android:height="155dp" android:gravity="center"><bitmap android:src="@drawable/tvp_mark" android:gravity="fill" android:filter="true"/></item></layer-list>\n'%NS)
put('drawable/tvp_open_icon.xml',X+'<layer-list %s><item android:width="288dp" android:height="288dp"><shape><solid android:color="#00000000"/></shape></item><item android:width="150dp" android:height="155dp" android:gravity="center"><bitmap android:src="@drawable/tvp_mark" android:gravity="fill" android:filter="true"/></item></layer-list>\n'%NS)
put('values-v31/styles.xml',X+"""<resources>
    <style name="TvpOpen" parent="@style/%s">
        <item name="android:windowBackground">@drawable/tvp_open</item>
        <item name="android:windowSplashScreenBackground">@color/default_background</item>
        <item name="android:windowSplashScreenAnimatedIcon">@drawable/tvp_open_icon</item>
    </style>
</resources>
"""%THEME)
