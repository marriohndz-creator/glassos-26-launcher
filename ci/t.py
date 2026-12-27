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

sh(f'adb install -r new.apk',300); sh(f'cmd package set-home-activity {P}/.MainActivity'); sh('input keyevent HOME'); time.sleep(14); home()
W,H=map(int,re.search(r'(\d+)x(\d+)',sh('wm size')).groups())
def drag(x,y0,y1,steps,gap):
    c=[f'input motionevent DOWN {x} {y0}']
    for k in range(1,steps+1): c+= [f'sleep {gap}',f'input motionevent MOVE {x} {int(y0+(y1-y0)*k/steps)}']
    c+=[f'sleep {gap}',f'input motionevent UP {x} {y1}']; sh('"'+'; '.join(c)+'"')
for lab,fx,a,b in [('icono',.33,.30,.60),('icono2',.12,.28,.50),('vacio',.33,.50,.80),('medio',.5,.55,.80),('corto',.4,.55,.65),('widget',.3,.15,.40)]:
    r=[]
    for k in range(4):
        drag(int(W*fx),int(H*a),int(H*b),6,0.05); time.sleep(3); n=names(); o='Cancelar' in n; r.append(o)
        if not o: shot(f'07-{lab}{k}'); print('UPDATE fallo',lab,n[:14],flush=True)
        home()
    print('UPDATE',lab,r,flush=True)
sh(f'input swipe {int(W*.85)} {int(H*.55)} {int(W*.15)} {int(H*.55)} 160'); time.sleep(2.5); home(); drag(W//3,int(H*.5),int(H*.8),6,.05); time.sleep(3); print('UPDATE tras biblioteca','Cancelar' in names(),flush=True); shot('07-abierto')
c=sh('logcat -d'); print('CRASH','\n'.join(re.findall(r'.*(?:FATAL EXCEPTION|E AndroidRuntime.*).*',c)[:30]))
