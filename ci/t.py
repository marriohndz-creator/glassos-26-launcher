import subprocess as sp,re,time,os
P='com.glassos.launcher'
def sh(c,t=120):
    try: return sp.run(c if c.startswith('adb') else 'adb shell '+c,shell=True,capture_output=True,text=True,timeout=t).stdout
    except sp.TimeoutExpired: return 'TIMEOUT'
os.makedirs('out',exist_ok=True)
def shot(n): sp.run(f'adb exec-out screencap -p > out/{n}.png',shell=True); print('shot',n,flush=True)
def nodes():
    sh('uiautomator dump /sdcard/u.xml'); x=sh('cat /sdcard/u.xml')
    return [(a or b,(int(l)+int(r))//2,(int(t)+int(d))//2) for a,b,l,t,r,d in re.findall(r'text="([^"]*)".*?content-desc="([^"]*)".*?bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"',x)]
def names(): return [n[0] for n in nodes() if n[0]]
def tap(txt,exact=True):
    for k in range(4):
        ns=nodes()
        for s,x,y in ns:
            if (s==txt if exact else txt.lower() in s.lower()): sh(f'input tap {x} {y}'); time.sleep(2.2); return True
        time.sleep(2)
    print('NOT FOUND',txt,[n[0] for n in ns if n[0]][:50],flush=True); return False
def home(): sh('input keyevent HOME'); time.sleep(2); sh('input keyevent HOME'); time.sleep(2)
def lp(txt,dy=90):
    for t,x,y in nodes():
        if t==txt: sh(f'input swipe {x} {y-dy} {x} {y-dy} 900'); time.sleep(2.2); return True
    print('NOT FOUND lp',txt); return False

API=int(sh('getprop ro.build.version.sdk').strip()); print('API',API,flush=True)
if API>=29: sh('cmd overlay enable com.android.internal.systemui.navbar.gestural'); time.sleep(4)
W,H=map(int,re.findall(r'(\d+)x(\d+)',sh('wm size'))[-1]); DEN=int(re.findall(r'(\d+)',sh('wm density'))[-1])/160
def top():
    r=re.findall(r'(?:topResumedActivity|mResumedActivity|ResumedActivity)[=:].*?([\w.]+)/',sh('dumpsys activity activities')); return r[0] if r else '?'
def pos(t):
    for n,x,y in nodes():
        if n==t: return x,int(y-45*DEN)
UP=f'input swipe {W//2} {H-4} {W//2} {int(H*.5)} 100'
def slow(k):
    for a in('transition_animation_scale','window_animation_scale','animator_duration_scale'): sh(f'settings put global {a} {k}')
    time.sleep(1)
def rec(name,actions,t):
    p=sp.Popen(f'adb shell screenrecord --size 720x1600 --time-limit {t} --bit-rate 12000000 /sdcard/{name}.mp4',shell=True); time.sleep(1.5); actions(); p.wait(); time.sleep(1); sp.run(f'adb pull /sdcard/{name}.mp4 out/{name}.mp4',shell=True)


def goh():
    sh('input keyevent HOME'); time.sleep(3)
def paging(tag):
    home(); sh(f'dumpsys gfxinfo {P} reset')
    for k in range(6): sh(f'input swipe {int(W*.85)} {int(H*.62)} {int(W*.12)} {int(H*.62)} 350'); time.sleep(1); sh(f'input swipe {int(W*.12)} {int(H*.62)} {int(W*.85)} {int(H*.62)} 350'); time.sleep(1)
    g=sh(f'dumpsys gfxinfo {P}'); print('FLUIDEZ',tag,re.findall(r'Total frames rendered: \d+|Janky frames: [^\n]*|(?:50|90)th percentile: \d+ms|50th gpu percentile: \d+ms',g)[:6],flush=True)


def anim(t,a):
    for k,v in(('transition_animation_scale',t),('window_animation_scale',t),('animator_duration_scale',a)): sh(f'settings put global {k} {v}')
    time.sleep(1)
def reopen(tag):
    r=[]
    for d in(.4,.7,1.0,1.5):
        g=0
        for k in range(5):
            sh(f'input tap {x} {y}'); time.sleep(3.5); sh(f'"input keyevent HOME; sleep {d}; input tap {x} {y}"'); time.sleep(3.5); g+= top()!=P; sh('input keyevent HOME'); time.sleep(3)
        r.append(f'{d}s:{g}/5')
    print('TRAZA reabrir',tag,r,flush=True)

def start(apk):
    print(sh(f'adb install -r {apk}',300)); sh(f'cmd package set-home-activity {P}/.MainActivity'); sh('input keyevent HOME'); time.sleep(16); home(); time.sleep(3)
    if any(n=='ALWAYS' for n in names()): tap('GlassOS 26'); tap('ALWAYS'); time.sleep(8); home()
    return names()


print('DATOS antes',API,sh("\"content insert --uri content://com.android.contacts/raw_contacts --bind account_type:s:local --bind account_name:s:local 2>&1; content query --uri content://com.android.contacts/raw_contacts --projection _id 2>&1\"")[:400],flush=True)
for n,t in (('Mamá López','5512345678'),('Dr. Ramón Pérez','5587654321'),('Camila Torres','5511112222')):
    sh("\"content insert --uri content://com.android.contacts/raw_contacts --bind account_type:s:local --bind account_name:s:local\"")
    rid=re.findall(r'_id=(\d+)',sh("\"content query --uri content://com.android.contacts/raw_contacts --projection _id\""))
    if not rid: print('sin contacto'); continue
    r=max(map(int,rid))
    sh(f"\"content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:{r} --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:'{n}'\"")
    sh(f"\"content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:{r} --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind data1:s:'{t}' --bind data2:i:2\"")
q="caller_is_syncadapter=true\\&account_name=local\\&account_type=LOCAL"
sh(f'"content insert --uri content://com.android.calendar/calendars?{q} --bind name:s:Casa --bind calendar_displayName:s:Casa --bind account_name:s:local --bind account_type:s:LOCAL --bind ownerAccount:s:local --bind calendar_access_level:i:700 --bind visible:i:1 --bind sync_events:i:1"')
cid=re.findall(r'_id=(\d+)',sh('"content query --uri content://com.android.calendar/calendars --projection _id"'))
b=int(time.time()*1000)+2*86400000
if cid: sh(f"\"content insert --uri content://com.android.calendar/events --bind calendar_id:i:{cid[-1]} --bind title:s:'Cita dentista' --bind dtstart:l:{b} --bind dtend:l:{b+3600000} --bind eventTimezone:s:UTC\"")
print('DATOS',sh('"content query --uri content://com.android.contacts/data/phones --projection display_name:data1"')[:300],cid,flush=True)
b=start('new.apk')


def isopen(): return any(n[0]=='Cerrar' for n in nodes())
def dlg():
    for t in ('Allow','ALLOW','While using the app','Permitir'):
        if any(n[0]==t for n in nodes()): return tap(t)


sh(f'cmd notification allow_listener {P}/{P}.system.NotificationBadgeService'); time.sleep(2)
sp.run('U=$(curl -s https://api.github.com/repos/TeamNewPipe/NewPipe/releases/latest | grep -o "https://[^\\"]*\\.apk" | head -1); curl -sL -o np.apk $U; adb install -r np.apk',shell=True)
sp.run('curl -sL -o fd.apk https://f-droid.org/F-Droid.apk; ls -l fd.apk; adb install -r fd.apk',shell=True)
sp.run('adb emu sms send 5551234 hola; adb emu sms send 5551234 otra',shell=True); time.sleep(6)
def lib():
    home()
    for _ in range(5):
        if any(n[0]=='Biblioteca de apps' for n in nodes()) : return True
        sh(f'input swipe {int(W*.85)} {int(H*.62)} {int(W*.12)} {int(H*.62)} 300'); time.sleep(2.5)
    print('NOT FOUND lib',names())

def at(t):
    r=[(x,y) for n,x,y in nodes() if n==t]; return r[0] if r else None
def down(n=1):
    for _ in range(n): sh(f'input swipe {W//2} {int(H*.75)} {W//2} {int(H*.3)} 500'); time.sleep(1.8)
def upp(n=1):
    for _ in range(n): sh(f'input swipe {W//2} {int(H*.4)} {W//2} {int(H*.85)} 400'); time.sleep(1.8)
pod=(W/DEN-47)/2
def cell(title,i):
    p=at(title)
    if not p: print('NOT FOUND cell',title,names()); return None
    left=p[0]-pod/2*DEN; topy=p[1]-(14+pod)*DEN; c=(pod-22)/3
    return int(left+(11+c*(i%3)+c/2)*DEN),int(topy+(11+c*(i//3)+c/2)*DEN)
def find(t,n=5):
    for _ in range(n):
        if at(t): return True
        down()
    print('NOT FOUND find',t,names()); return False

def mapa(tag):
    ns=[(n,x,y) for n,x,y in nodes() if n and n not in ('Quitar',)]
    print('TRAZA',tag,[f'{n}@{x},{y}' for n,x,y in ns],flush=True); return {n:(x,y) for n,x,y in ns}
def ic(m,n):  # centro del icono, no de la etiqueta
    if n not in m: print('NOT FOUND',n); return (W//2,H//2)
    x,y=m[n]; return x,int(y-41*DEN)
def ev(k,x,y): sh(f'input motionevent {k} {int(x)} {int(y)}')
def drag(a,b,name=None,edge=None,hold=1.2,pre=.5):
    if API<30: sh(f'input draganddrop {int(a[0])} {int(a[1])} {int(b[0])} {int(b[1])} 2600'); time.sleep(2.5); return
    ev('DOWN',*a); time.sleep(pre)
    ev('MOVE',a[0]+6*DEN,a[1]+20*DEN); time.sleep(.3)
    ev('MOVE',(a[0]+b[0])/2,(a[1]+b[1])/2); time.sleep(.2)
    if edge: ev('MOVE',edge,b[1]); time.sleep(3.2)
    ev('MOVE',b[0],b[1]); time.sleep(hold)
    if name: shot(name)
    ev('UP',*b); time.sleep(2.5)



home(); m=mapa('inicio')
def menu(n):
    p=ic(mapa('m'),n); sh(f'input swipe {p[0]} {p[1]} {p[0]} {p[1]} 1200'); time.sleep(2.5)
def ajustes(tab):
    home(); p=ic(mapa('a'),'Clock'); sh(f'input swipe {p[0]} {p[1]} {p[0]} {p[1]} 1200'); time.sleep(2.5); tap('Editar inicio'); time.sleep(2); tap('Cristal 26'); time.sleep(3); tap(tab); time.sleep(2)
# icono y nombre
menu('Photos'); tap('Más opciones'); time.sleep(3); shot('01-menu'); tap('Ícono y nombre'); time.sleep(3.5); shot('02-icono'); print('TRAZA hoja',names()[:12])
a=at('Original'); sh(f'input tap {int(28*DEN+20*DEN)} {int(a[1]+95*DEN)}'); time.sleep(2)
sh(f'input tap {W//2} {int(a[1]+95*DEN)}'); time.sleep(3); shot('03-elegido')
f=[(x,y) for n,x,y in nodes() if n=='Photos']; print('TRAZA campo',f)
if f:
    y=min(v for _,v in f if v>H*.2) if any(v>H*.2 for _,v in f) else f[0][1]
    sh(f'input tap {int(W*.8)} {int(a[1]-62*DEN)}'); time.sleep(2.5); sh('input text X'); time.sleep(2); shot('04-nombre')
for _ in range(3):
    if not at('Ícono y nombre'): break
    sh('input keyevent BACK'); time.sleep(2)
time.sleep(1); shot('05-inicio'); m=mapa('renombrada')
home(); tap('Buscar'); time.sleep(3); sh('input text photosx'); time.sleep(3); shot('06-spotlight'); print('TRAZA busca',names()[:8]); sh('input keyevent BACK'); time.sleep(1); sh('input keyevent BACK'); time.sleep(1)
# diseño
ajustes('Diseño'); shot('07-diseno'); print('TRAZA diseno',names()[-22:])
c=at('COLUMNAS'); 
if c:
    seg=lambda k,n: int(28*DEN+(W-56*DEN)*(k+.5)/n)
    y=int(c[1]+36*DEN); sh(f'input tap {seg(3,4)} {y}'); time.sleep(3); shot('08-6col'); sh(f'input tap {seg(0,4)} {y}'); time.sleep(3); shot('09-3col'); sh(f'input tap {seg(1,4)} {y}'); time.sleep(3)
    t1=at('TAMAÑO DE ÍCONOS')
    if t1: yy=int(t1[1]+34*DEN); sh(f'input swipe {W//2} {yy} {int(W*.9)} {yy} 700'); time.sleep(2.5); shot('10-grandes'); sh(f'input swipe {int(W*.9)} {yy} {int(W*.1)} {yy} 700'); time.sleep(2.5); shot('11-chicos'); sh(f'input tap {W//2} {yy}'); time.sleep(2)
sh('input keyevent BACK'); time.sleep(2); home(); m2=mapa('tras tamanos'); print('TRAZA MISMO ORDEN',[k for k in m if m[k]!=m2.get(k)][:10])
# color del fondo
ajustes('Estilo'); tap('Tintado'); time.sleep(2); tap('Tu fondo'); time.sleep(3); shot('12-tinte')
# pantallas
tap('Pantallas'); time.sleep(2); shot('13-pantallas'); tap('Trabajo'); time.sleep(3); tap('Noche'); time.sleep(3); shot('14-guardadas'); print('TRAZA pantallas',names()[-14:])
tap('Estilo'); time.sleep(2); tap('Natural'); time.sleep(2); sh('input keyevent BACK'); time.sleep(2); home()
menu('Maps'); tap('Quitar del inicio'); time.sleep(2); home(); n=mapa('noche sin mapas'); shot('15-noche')
y=int(n['Buscar'][1]-60*DEN)
if API>=30: sh(f'"input tap {W//2} {y} & sleep 0.13; input tap {W//2} {y}; wait"'); time.sleep(4); shot('16-doble'); print('TRAZA doble',names()[:14],'Trabajo' in names())
if not at('Trabajo'): ajustes('Pantallas')
tap('Trabajo'); time.sleep(6); shot('17-trabajo'); tr=mapa('trabajo'); print('TRAZA Maps en trabajo','Maps' in tr)
ajustes('Pantallas'); print('TRAZA lista',names()[-14:]); tap('Noche'); time.sleep(6); no=mapa('noche otra vez'); print('TRAZA Maps en noche','Maps' in no)
sh(f'am force-stop {P}'); sh('input keyevent HOME'); time.sleep(14); home(); g=mapa('reinicio'); shot('18-reinicio'); print('TRAZA IGUAL',set(g)==set(no)); 
sh(f'dumpsys gfxinfo {P} reset'); time.sleep(6); print('IDLE',re.findall(r'Total frames rendered: \d+',sh(f'dumpsys gfxinfo {P}')))
c=sp.run('adb logcat -d',shell=True,capture_output=True).stdout.decode('utf8','replace'); print('CRASH','\n'.join(re.findall(r'.*(?:FATAL EXCEPTION|E AndroidRuntime.*).*',c)[:30]))
