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

W=H=0
def isopen(): return 'Cancelar' in names()
for apk in('old','new'):
    sh(f'adb uninstall {P}'); sh(f'adb install -r {apk}.apk',300); sh(f'cmd package set-home-activity {P}/.MainActivity'); sh('input keyevent HOME'); time.sleep(14); home()
    W,H=map(int,re.search(r'(\d+)x(\d+)',sh('wm size')).groups())
    for lab,x,y0,y1,ms in [('icono .30-.60 250',.33,.30,.60,250),('vacio .50-.80 250',.33,.50,.80,250),('vacio .50-.80 600',.33,.50,.80,600),('vacio .60-.85 250',.33,.60,.85,250),('vacio .60-.85 600',.33,.60,.85,600),('medio .5 .50-.80 400',.5,.50,.80,400)]:
        r=[]
        for _ in range(3):
            sh(f'input swipe {int(W*x)} {int(H*y0)} {int(W*x)} {int(H*y1)} {ms}'); time.sleep(3); o=isopen(); r.append(o)
            if o: home()
        print('UPDATE',apk,lab,r,flush=True)
    sh(f'input swipe {int(W*.85)} {int(H*.55)} {int(W*.15)} {int(H*.55)} 160'); time.sleep(2.5); home()
    sh(f'input swipe {W//3} {int(H*.5)} {W//3} {int(H*.8)} 400'); time.sleep(3); print('UPDATE',apk,'tras biblioteca',isopen(),flush=True); shot('07-'+apk)
    home()
    for t,x,y in nodes():
        if t=='Buscar': sh(f'input tap {x} {y}'); time.sleep(3); print('UPDATE',apk,'toque Buscar',isopen(),flush=True); break
c=sh('logcat -d'); print('CRASH','\n'.join(re.findall(r'.*(?:FATAL EXCEPTION|E AndroidRuntime.*).*',c)[:30]))
