import subprocess as sp,re,sys,time,os
apk,tag=sys.argv[1:3]; P='com.glassos.launcher'
def sh(c,t=90):
    try: return sp.run('adb shell '+c if not c.startswith('adb') else c,shell=True,capture_output=True,text=True,timeout=t).stdout
    except sp.TimeoutExpired: return 'TIMEOUT'
os.makedirs('out',exist_ok=True)
def shot(n): sp.run(f'adb exec-out screencap -p > out/{tag}-{n}.png',shell=True); print('shot',n,flush=True)
def nodes():
    sh('uiautomator dump /sdcard/u.xml'); x=sh('cat /sdcard/u.xml')
    return [(a or b,(int(l)+int(r))//2,(int(t)+int(d))//2) for a,b,l,t,r,d in re.findall(r'text="([^"]*)".*?content-desc="([^"]*)".*?bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"',x)]
def tap(txt,exact=False):
    for s,x,y in nodes():
        if (s==txt if exact else txt.lower() in s.lower()): sh(f'input tap {x} {y}'); time.sleep(2); return True
    print('NOT FOUND',txt,[n[0] for n in nodes() if n[0]][:60]); return False
def perf(name,cmds,rep=6):
    sh(f'dumpsys gfxinfo {P} reset')
    for _ in range(rep):
        for c in cmds: sh(c); time.sleep(.7)
    g=sh(f'dumpsys gfxinfo {P}'); f=lambda k:(re.search(k+r': ([^\n]+)',g) or [0,'?'])[1]
    print('PERF',tag,name,'frames',f('Total frames rendered'),'| p50',f('50th percentile'),'p90',f('90th percentile'),'p95',f('95th percentile'),'| gpu50',f('50th gpu percentile'),'gpu90',f('90th gpu percentile'),flush=True)
print(sh(f'adb uninstall {P}'),sh(f'adb install -r {apk}',300))
sh('logcat -c'); sh(f'cmd package compile -m speed -f {P}',300)
sh(f'cmd package set-home-activity {P}/.MainActivity'); sh('input keyevent HOME'); time.sleep(12); sh('input keyevent HOME'); time.sleep(5)
W,H=map(int,re.search(r'(\d+)x(\d+)',sh('wm size')).groups()); print(W,H)
shot('01-sistema')
sh(f'input swipe {W//2} {int(H*.70)} {W//2} {int(H*.70)} 900'); time.sleep(2); shot('02-edicion')
if tap('Cristal 26'):
    shot('03-panel'); sh(f'input swipe {W//2} {int(H*.88)} {W//2} {int(H*.62)} 500'); time.sleep(1.5); tap('iOS 26',True); time.sleep(4); shot('05-fondo'); sh('input keyevent BACK'); time.sleep(1); sh('input keyevent BACK')
time.sleep(2); shot('06-home')
L=f'input swipe {int(W*.85)} {int(H*.55)} {int(W*.15)} {int(H*.55)} 160'; R=f'input swipe {int(W*.15)} {int(H*.55)} {int(W*.85)} {int(H*.55)} 160'
perf('paginas',[L,R])
sp.Popen(f'adb shell input swipe {int(W*.9)} {int(H*.55)} {int(W*.3)} {int(H*.55)} 4000',shell=True); time.sleep(2.2); shot('07-a-media-pagina'); time.sleep(4)
for _ in range(4): sh(L); time.sleep(1)
shot('08-biblioteca'); sh('input keyevent HOME'); time.sleep(2)
D=f'input swipe {W//3} {int(H*.45)} {W//3} {int(H*.75)} 250'
perf('spotlight',[D,'input keyevent BACK','input keyevent BACK'],5)
sp.Popen(f'adb shell input swipe {W//3} {int(H*.45)} {W//3} {int(H*.56)} 4000',shell=True); time.sleep(3.2); shot('09-tirando'); time.sleep(3)
sh(D); time.sleep(2.5); shot('10-spotlight'); sh('input keyevent HOME'); time.sleep(2)
sh('input keyevent HOME'); time.sleep(2)

def lp(txt):
    for t,x,y in nodes():
        if t==txt and y<H*.8: sh(f'input swipe {x} {y-90} {x} {y-90} 900'); time.sleep(2); return True
if lp('Maps'):
    shot('12-menu')
    if tap('Mover a carpeta'): shot('13-selector'); tap('Crear',True); time.sleep(2)
if lp('Gmail') and tap('Mover a carpeta'): tap('Carpeta',True); time.sleep(2)
sh('input keyevent HOME'); time.sleep(2); shot('14-home-carpeta')
f=[n for n in nodes() if n[0]=='Carpeta']
if f:
    x,y=f[0][1:]; perf('carpeta',[f'input tap {x} {y-90}','input keyevent BACK'],5); sh(f'input tap {x} {y-90}'); time.sleep(2); shot('11-carpeta'); sh('input keyevent BACK'); time.sleep(1.5)
for t,x,y in nodes():
    if t=='Settings': sh(f'input tap {x} {y-90}'); time.sleep(4); shot('15-app'); sh('input keyevent HOME'); time.sleep(3); shot('16-regreso'); break
sh(f'dumpsys gfxinfo {P} reset'); time.sleep(10); print('IDLE',tag,re.findall(r'Total frames rendered: \d+',sh(f'dumpsys gfxinfo {P}')))
c=sh('logcat -d'); print('CRASH',tag,'\n'.join(re.findall(r'.*(?:FATAL EXCEPTION|E AndroidRuntime.*).*',c)[:25])); print('SHADER',re.findall(r'.*(?:RuntimeShader|SkSL|skia).*',c)[:8])
