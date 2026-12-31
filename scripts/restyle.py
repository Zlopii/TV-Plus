"""Gives the screens that stay original (player, dialogs, menus, settings, logins) the new look. Safe to run more than once."""
import re,sys,os,shutil
A=sys.argv[1]+'/res/'; N=os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
X='<?xml version="1.0" encoding="utf-8"?>\n'; NS='xmlns:android="http://schemas.android.com/apk/res/android"'
BG,PANEL,HI,INK,ACC,DARK='#ff0e1011','#ff1a1d1f','#ff2b2f32','#fff8f6f1','#ffffcb45','#ff111314'
def rd(f): return open(A+f,encoding='utf8').read()
def wr(f,s):
    if os.path.exists(A+f) and rd(f)==s: return
    open(A+f,'w',encoding='utf8',newline='\n').write(s); print('restyled',f)
for w in (400,600,700): 
    if not os.path.exists(A+'font/tvp%d.ttf'%w): shutil.copy(N+'/assets/tvplus/ui%d.ttf'%w,A+'font/tvp%d.ttf'%w)

def shape(fill,r,stroke='',extra=''): return '<shape %s android:shape="rectangle"><solid android:color="%s"/><corners android:radius="%s"/>%s%s</shape>'%('%s',fill,r,stroke,extra)
def root(s): return X+s.replace('%s',NS,1)+'\n'
def inner(s): return s.replace('%s ','',1)
LINE='<stroke android:width="1dp" android:color="#26ffffff"/>'
wr('drawable/tvp_dialog.xml',X+'<inset %s android:insetLeft="16dp" android:insetRight="16dp" android:insetTop="16dp" android:insetBottom="16dp">%s</inset>\n'%(NS,inner(shape(PANEL,'16dp',LINE))))
wr('drawable/tvp_popup.xml',root(shape(PANEL,'12dp',LINE)))
wr('drawable/tvp_item.xml',X+'<selector %s><item android:state_pressed="true">%s</item><item>%s</item></selector>\n'%(NS,inner(shape('#59ffffff','8dp')),inner(shape('#38ffffff','8dp'))))
wr('drawable/tvp_btn.xml',X+'<inset %s android:insetLeft="4dp" android:insetRight="4dp" android:insetTop="4dp" android:insetBottom="4dp"><selector><item android:state_focused="true">%s</item><item android:state_pressed="true">%s</item><item>%s</item></selector></inset>\n'%(NS,inner(shape(INK,'24dp')),inner(shape(INK,'24dp')),inner(shape('#00ffffff','24dp'))))
wr('color/tvp_btn_text.xml',X+'<selector %s><item android:state_focused="true" android:color="%s"/><item android:state_pressed="true" android:color="%s"/><item android:color="%s"/></selector>\n'%(NS,DARK,DARK,INK))
for f,d in (('primary','lb_control_button_diameter'),('secondary','lb_control_button_secondary_diameter')):
    sz='<size android:width="@dimen/%s" android:height="@dimen/%s"/>'%(d,d)
    wr('drawable/lb_control_button_%s.xml'%f,X+'<selector %s android:constantSize="true"><item android:state_focused="true"><shape android:shape="oval"><solid android:color="#40ffffff"/><stroke android:width="2dp" android:color="%s"/>%s</shape></item><item><shape android:shape="oval"><solid android:color="#00000000"/>%s</shape></item></selector>\n'%(NS,INK,sz,sz))
s=rd('drawable/lb_selectable_item_rounded_rect.xml'); wr('drawable/lb_selectable_item_rounded_rect.xml',s.replace('3.0dp','10.0dp'))

c=rd('values/colors.xml')
for k,v in dict(default_background=BG,icon_background='#00000000',icon_alt_background='#00000000',fastlane_background=PANEL,selected_background=PANEL,selected_background2=HI,lb_default_brand_color=PANEL,lb_default_brand_color_dark=BG,
        lb_preference_decor_list_background=PANEL,lb_preference_item_category_text_color=ACC,colorAccent=ACC,lb_guidedactions_background=PANEL,lb_guidedactions_background_dark=BG,
        lb_playback_progress_color_no_theme=ACC,lb_playback_icon_highlight_no_theme=ACC,av_dark_blue=ACC,av_deep_orange=ACC,av_green=ACC,av_light_blue=ACC,av_orange=ACC,av_red=ACC,av_yellow=INK,material_deep_teal_200=ACC,material_deep_teal_500=ACC,preference_fallback_accent_color=ACC,
        highlighted_text_material_dark='#66ffcb45',highlighted_text_material_light='#66ffcb45',lb_basic_card_bg_color=PANEL,lb_basic_card_info_bg_color=HI,button_material_dark=HI).items():
    c,n=re.subn(r'(<color name="%s">)[^<]*'%k,lambda m:m.group(1)+v,c); assert n==1,k
wr('values/colors.xml',c)

s=rd('values/styles.xml')
for a,b in (('sans-serif-light','@font/tvp700'),('sans-serif-medium','@font/tvp700'),('sans-serif-condensed-light','@font/tvp400'),('sans-serif-condensed','@font/tvp600'),('sans-serif-regular','@font/tvp400'),('sans-serif','@font/tvp400')):
    s=s.replace('<item name="android:fontFamily">%s</item>'%a,'<item name="android:fontFamily">%s</item>'%b)
def put(style,items):
    global s
    i=s.index('<style name="%s"'%style); j=s.index('</style>',i); b=s[i:j]
    for k,v in items.items():
        it='<item name="%s">%s</item>'%(k,v)
        b,n=re.subn(r'<item name="%s">[^<]*</item>'%re.escape(k),lambda m:it,b)
        if not n: b=b.rstrip()+'\n        '+it+'\n    '
    s=s[:i]+b+s[j:]
put('Theme.LeanbackBase',{'android:colorBackground':'@color/default_background','android:windowBackground':'@color/default_background','android:alertDialogTheme':'@style/TvpDialog','android:colorControlHighlight':'#40ffffff','playbackProgressPrimaryColor':'@color/lb_playback_progress_color_no_theme'})
put('Widget.Leanback.GuidanceIconStyle',{'android:layout_width':'220.0dp','android:background':'@null'})
put('MyPopupMenu',{'android:popupBackground':'@drawable/tvp_popup','android:listChoiceBackgroundIndicator':'@drawable/tvp_item','android:popupMenuStyle':'@style/TvpPopup'})
s=re.sub(r' *<style name="(TvpPopup|TvpDialog|TvpDialogButton|TvpDialogTitle|TvpOpen)".*?</style>\n','',s,flags=re.S)
if 1:
    s=s.replace('</resources>','''    <style name="TvpPopup" parent="@android:style/Widget.Material.PopupMenu">
        <item name="android:popupBackground">@drawable/tvp_popup</item>
    </style>
</resources>''')
if 1:
    s=s.replace('</resources>','''    <style name="TvpDialog" parent="@android:style/Theme.Material.Dialog.Alert">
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
    <style name="TvpOpen" parent="@style/Theme.Leanback">
        <item name="android:windowBackground">@drawable/tvp_open</item>
    </style>
</resources>'''%(ACC,INK,INK,INK))
wr('values/styles.xml',s)
for f in os.listdir(A+'layout'):
    if 'preference' in f:
        t=rd('layout/'+f); wr('layout/'+f,re.sub(r'android:fontFamily="sans-serif[^"]*"','android:fontFamily="@font/tvp%d"'%(700 if f=='leanback_preference_fragment.xml' else 400),t))
# the opening screen: the icon on the background colour, drawn by the system before the app runs; home fades in over it
wr('drawable/tvp_open.xml',X+'<layer-list %s><item android:drawable="@color/default_background"/><item android:width="150dp" android:height="155dp" android:gravity="center"><bitmap android:src="@drawable/tvp_mark" android:gravity="fill" android:filter="true"/></item></layer-list>\n'%NS)
wr('drawable/tvp_open_icon.xml',X+'<layer-list %s><item android:width="288dp" android:height="288dp"><shape><solid android:color="#00000000"/></shape></item><item android:width="150dp" android:height="155dp" android:gravity="center"><bitmap android:src="@drawable/tvp_mark" android:gravity="fill" android:filter="true"/></item></layer-list>\n'%NS)
os.makedirs(A+'values-v31',exist_ok=True)
wr('values-v31/styles.xml',X+"""<resources>
    <style name="TvpOpen" parent="@style/Theme.Leanback">
        <item name="android:windowBackground">@drawable/tvp_open</item>
        <item name="android:windowSplashScreenBackground">@color/default_background</item>
        <item name="android:windowSplashScreenAnimatedIcon">@drawable/tvp_open_icon</item>
    </style>
</resources>
""")
# old green marks in the original drawings
for f in os.listdir(A+'drawable')+['../layout/'+x for x in os.listdir(A+'layout')]:
    if f.endswith('.xml'):
        t=rd('drawable/'+f); wr('drawable/'+f,re.sub(r'#(88|44)(03ae3c|3aa76d|41ba7a)',r'#\1ffcb45',t).replace('"#ffff00"','"'+ACC+'"'))
# the old dark red background behind lists and logins
wr('drawable/bg_gradient.xml',root(shape(BG,'0dp')))
