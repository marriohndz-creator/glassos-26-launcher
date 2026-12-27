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
    ns=nodes()
    for s,x,y in ns:
        if (s==txt if exact else txt.lower() in s.lower()): sh(f'input tap {x} {y}'); time.sleep(2.2); return True
    print('NOT FOUND',txt,[n[0] for n in ns if n[0]][:50],flush=True); return False
def home(): sh('input keyevent HOME'); time.sleep(2); sh('input keyevent HOME'); time.sleep(2)
def lp(txt,dy=90):
    for t,x,y in nodes():
        if t==txt: sh(f'input swipe {x} {y-dy} {x} {y-dy} 900'); time.sleep(2.2); return True
    print('NOT FOUND lp',txt); return False
print(sh('adb install -r old.apk',300)); sh('logcat -c')
sh(f'cmd package set-home-activity {P}/.MainActivity'); sh('input keyevent HOME'); time.sleep(14); home(); shot('00-v1019'); print('NODES old',names(),flush=True)
print(sh('adb install -r new.apk',300)); time.sleep(2); home(); time.sleep(8); shot('01-inicio'); a=names(); print('NODES new',a,flush=True)
W,H=map(int,re.search(r'(\d+)x(\d+)',sh('wm size')).groups())
for k in range(5):
    sh('adb install -r new.apk',300); sh('input keyevent HOME'); time.sleep(6); b=names(); keep=[q for q in a if not re.search(r'\d',q)]
    print('UPDATE',k,'igual' if [q for q in b if not re.search(r'\d',q)]==keep else b,flush=True)
home(); shot('02-tras-5-actualizaciones')
mid=[q for q in nodes() if H*.25<q[2]<H*.75 and q[0]]
app=next((q[0] for q in mid if q[0] in('Photos','Maps','Gmail','Clock','YouTube')),None)
if app and lp(app):
    shot('03-menu'); tap('Más opciones'); shot('04-menu-mas'); sh('input keyevent BACK'); time.sleep(1.5)
for f in('Ocio','Social','Trabajo','Utilidades'):
    q=next((n for n in nodes() if n[0]==f),None)
    if q: sh(f'input tap {q[1]} {q[2]-90}'); time.sleep(2.5); shot('05-carpeta'); sh('input keyevent BACK'); time.sleep(1.5); break
L=f'input swipe {int(W*.85)} {int(H*.55)} {int(W*.15)} {int(H*.55)} 160'
sh(L); time.sleep(2.5); shot('06-biblioteca'); home()
sh(f'input swipe {W//3} {int(H*.50)} {W//3} {int(H*.80)} 250'); time.sleep(3); shot('07-spotlight'); sh('input keyevent BACK'); time.sleep(1); home()
sh(f'input swipe {W//2} {int(H*.72)} {W//2} {int(H*.72)} 900'); time.sleep(2); shot('08-edicion')
if tap('Cristal 26'):
    shot('09-panel-estilo'); tap('Diseño'); shot('10-panel-diseno'); tap('Sistema'); shot('11-panel-sistema')
    if not tap('Restaurar mi pantalla anterior'):
        sh(f'input swipe {W//2} {int(H*.86)} {W//2} {int(H*.62)} 400'); time.sleep(1.5); tap('Restaurar mi pantalla anterior')
    time.sleep(3); shot('12-restaurado'); print('RESTORED',names(),flush=True)
sh(f'am force-stop {P}'); sh('input keyevent HOME'); time.sleep(7); shot('13-restaurado-reinicio')
sh(f'input swipe {W//2} {int(H*.72)} {W//2} {int(H*.72)} 900'); time.sleep(2)
if tap('Cristal 26'):
    tap('Sistema'); tap('Restaurar mi pantalla anterior') or (sh(f'input swipe {W//2} {int(H*.86)} {W//2} {int(H*.62)} 400'),time.sleep(1.5),tap('Restaurar mi pantalla anterior')); time.sleep(2); print('BACK TO TIDY',names(),flush=True)
home(); sh(f'input swipe {W//2} {int(H*.72)} {W//2} {int(H*.72)} 900'); time.sleep(2)
if tap('Cristal 26'):
    sh(f'input swipe {W//2} {int(H*.88)} {W//2} {int(H*.62)} 500'); time.sleep(1.5); tap('Sistema') if False else None
    q=[n for n in nodes() if n[0]=='Sistema']
    if len(q)>1: sh(f'input tap {q[-1][1]} {q[-1][2]}'); time.sleep(3); shot('14-panel-fondo-sistema'); home(); shot('15-inicio-fondo-sistema')
home(); sh(f'dumpsys gfxinfo {P} reset'); time.sleep(10); print('IDLE',re.findall(r'Total frames rendered: \d+',sh(f'dumpsys gfxinfo {P}')))
c=sh('logcat -d'); print('CRASH','\n'.join(re.findall(r'.*(?:FATAL EXCEPTION|E AndroidRuntime.*).*',c)[:30]))
