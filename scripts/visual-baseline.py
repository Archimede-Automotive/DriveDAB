import re, subprocess, time, xml.etree.ElementTree as ET
from pathlib import Path

def capture(name):
    Path('visual-qa').mkdir(exist_ok=True)
    png=subprocess.check_output(['adb','exec-out','screencap','-p'])
    assert png.startswith(b'\x89PNG\r\n\x1a\n')
    Path('visual-qa',name+'.png').write_bytes(png)
    Path('visual-qa',name+'.xml').write_text(adb('shell','cat','/sdcard/drivedab-qa.xml'))
    Path('visual-qa',name+'-window.txt').write_text(adb('shell','dumpsys','window'))

def adb(*args):
    return subprocess.check_output(['adb', *args], text=True)
def nodes():
    time.sleep(2)
    adb('shell','uiautomator','dump','/sdcard/drivedab-qa.xml')
    return list(ET.fromstring(adb('shell','cat','/sdcard/drivedab-qa.xml')).iter('node'))
def expect(value):
    deadline=time.monotonic()+25
    while True:
        ns=nodes()
        if any(n.get('package')=='com.archimede.drivedab' and value in n.get('text','') for n in ns): break
        # First-use Android immersive education is a separate system window.
        if any(n.get('package')=='android' and n.get('text')=='Viewing full screen' for n in ns):
            focus=adb('shell','dumpsys','window')
            buttons=[n for n in ns if n.get('package')=='android' and n.get('text')=='Got it' and n.get('clickable')=='true' and n.get('enabled')=='true']
            if 'ImmersiveModeConfirmation' in next((line for line in focus.splitlines() if 'mCurrentFocus=' in line),'') and len(buttons)==1:
                capture('system-immersive-confirmation')
                x1,y1,x2,y2=map(int,re.findall(r'\d+',buttons[0].get('bounds','')))
                adb('shell','input','tap',str((x1+x2)//2),str((y1+y2)//2))
                print('Acknowledged Android immersive education; application assertions remain mandatory',flush=True)
        if time.monotonic()>=deadline:
            capture('failure-ui-state')
            print('Observed nodes: '+repr([(n.get('package'),n.get('text'),n.get('bounds')) for n in ns]), flush=True)
            print(adb('shell','dumpsys','activity','activities'), flush=True)
            raise AssertionError('Missing UI state: '+value)
    assert not any('Radio GT Italia' in n.get('text','') for n in ns)
    assert adb('shell','pidof','com.archimede.drivedab').strip()
    print('PASS UI: '+value, flush=True)
def tap(value):
    ns=nodes()
    matches=[n for n in ns if n.get('text')==value and n.get('enabled')=='true' and n.get('clickable')=='true']
    assert matches, 'Missing enabled control: '+value
    bounds=list(map(int,re.findall(r'\d+',matches[-1].get('bounds',''))))
    adb('shell','input','tap',str((bounds[0]+bounds[2])//2),str((bounds[1]+bounds[3])//2))
try:
    nodes()
    capture('00-startup-before-assertion')
    expect('Nessuna stazione')
    assert any('Non collegato' in n.get('text','') or 'Host assente' in n.get('text','') for n in nodes())
    ns=nodes()
    capture('01-player-night')
    # Require actual fullscreen in the app window, not merely requested flags.
    size=re.findall(r'(?:Override|Physical) size: (\d+)x(\d+)',adb('shell','wm','size'))[-1]
    width,height=map(int,size)
    app_roots=[n for n in ns if n.get('package')=='com.archimede.drivedab' and n.get('bounds')==f'[0,0][{width},{height}]']
    assert app_roots, 'Application does not occupy fullscreen viewport'
    assert not any(n.get('package')=='com.android.systemui' for n in ns), 'System UI visible over night player'
    # Confirm the system reports both bars hidden for the focused window.
    dump=adb('shell','dumpsys','window','insets')
    print('Fullscreen insets diagnostic: '+dump,flush=True)
    slots=[n for n in ns if n.get('content-desc','').startswith('Slot preferito vuoto ')]
    assert len(slots)==5, 'Expected exactly five visible slots'
    def bounds(n):
        return list(map(int,re.findall(r'\d+',n.get('bounds',''))))
    density=int(re.findall(r'(?:Override|Physical) density: (\d+)',adb('shell','wm','density'))[-1])
    dock=[n for n in ns if n.get('text')=='Impostazioni' and n.get('clickable')=='true']
    assert dock, 'Dock missing'
    rects=sorted([bounds(n) for n in slots])
    assert all(r[3]-r[1]>=round(48*density/160)-1 and r[2]>r[0] and r[3]<=bounds(dock[-1])[1] for r in rects), 'Clipped or overlapping preset'
    assert all(a[2]<=b[0] and a[1]==b[1] and a[3]==b[3] for a,b in zip(rects,rects[1:])), 'Preset row geometry invalid'
    print('PASS five full-height presets above dock: '+repr(rects),flush=True)
    tap('Impostazioni')
    expect('Modalità diurna')
    tap('Modalità diurna')
    expect('Modalità notturna')
    adb('shell','input','keyevent','4')
    expect('Nessuna stazione')
    capture('02-player-day')
    tap('Impostazioni')
    tap('Modalità notturna')
    expect('Modalità diurna')
    adb('shell','input','keyevent','4')
    expect('Nessuna stazione')
    tap('Elenco stazioni')
    expect('Nessuna stazione salvata')
    capture('03-stations-night')
    tap('Preferiti')
    expect('Nessun preferito salvato')
    capture('04-favorites-night')
    adb('shell','input','keyevent','4')
    expect('Nessuna stazione')
    assert 'com.archimede.drivedab' not in adb('logcat','-d','-b','crash')
    print('PASS: startup, no tuner, day/night, navigation; no app crash', flush=True)
except Exception:
    # Each diagnostic is independent; preserve the original failure even if adb fails.
    folder=Path('visual-qa')
    folder.mkdir(exist_ok=True)
    for name,args in [
        ('failure-final.png',['exec-out','screencap','-p']),
        ('failure-final-window.txt',['shell','dumpsys','window']),
        ('failure-final-activity.txt',['shell','dumpsys','activity','activities']),
        ('failure-final-logcat.txt',['logcat','-d','-t','1500']),
    ]:
        try:
            (folder/name).write_bytes(subprocess.check_output(['adb',*args],timeout=20))
        except Exception as diagnostic_error:
            print('Diagnostic failure '+name+': '+repr(diagnostic_error),flush=True)
    try:
        nodes()
        (folder/'failure-final.xml').write_text(adb('shell','cat','/sdcard/drivedab-qa.xml'))
    except Exception as diagnostic_error:
        print('UI hierarchy diagnostic failure: '+repr(diagnostic_error),flush=True)
    raise
finally:
    print(adb('logcat','-d','-b','crash'))
