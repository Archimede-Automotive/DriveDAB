import argparse, re, subprocess, time, xml.etree.ElementTree as ET
from g2_focus import focused_owner,package_uid
def adb(*args):
    return subprocess.check_output(['adb', *args], text=True, timeout=40, stderr=subprocess.STDOUT)
def nodes():
    # UiAutomation may briefly return a null root while the fullscreen
    # confirmation window is being attached. Never reuse an earlier XML.
    path='/sdcard/drivedab-qa.xml'
    last=None
    for attempt in range(4):
        time.sleep(2)
        try:
            adb('shell','rm','-f',path)
            output=adb('shell','uiautomator','dump',path)
            if 'ERROR:' in output:
                raise ValueError(output.strip()[:160])
            root=ET.fromstring(adb('shell','cat',path))
            ns=list(root.iter('node'))
            if root.tag!='hierarchy' or not ns:
                raise ValueError('Empty fresh accessibility hierarchy')
            return ns
        except (subprocess.CalledProcessError,subprocess.TimeoutExpired,ET.ParseError,ValueError) as exc:
            last=str(exc)[:160]
            print('UI hierarchy attempt '+str(attempt+1)+'/4 failed; '+last,flush=True)
    raise AssertionError('No valid fresh accessibility hierarchy: '+str(last))
PACKAGE='com.archimede.drivedab'
def current_focus(uid):
    return focused_owner(adb('shell','dumpsys','window'),PACKAGE,uid)
def app_nodes():
    # A valid XML can still describe a transient system overlay. Never treat
    # a partially visible app as a completed startup/navigation assertion.
    uid=package_uid(adb('shell','cmd','package','list','packages','-U',PACKAGE),PACKAGE)
    deadline=time.monotonic()+35
    dismissed=False
    last=''
    while True:
        before,owned_before=current_focus(uid)
        ns=nodes()
        focus,owned=current_focus(uid)
        last=focus
        if 'Application Not Responding:' in focus or 'Application Error:' in focus:
            raise AssertionError('Unexpected error window: '+focus)
        if 'ImmersiveModeConfirmation' in focus:
            buttons=[n for n in ns if n.get('package')=='android' and n.get('text')=='Got it' and n.get('enabled')=='true' and n.get('clickable')=='true']
            if not dismissed and len(buttons)==1:
                x1,y1,x2,y2=map(int,re.findall(r'\d+',buttons[0].get('bounds','')))
                adb('shell','input','tap',str((x1+x2)//2),str((y1+y2)//2))
                dismissed=True
                print('Confirmed Android fullscreen education dismissed',flush=True)
        elif owned and owned_before and before==focus:
            app=[n for n in ns if n.get('package')==PACKAGE]
            if app and ns[0].get('package')==PACKAGE:
                assert adb('shell','pidof',PACKAGE).strip()
                assert PACKAGE not in adb('logcat','-d','-b','crash')
                return app
        if time.monotonic()>=deadline:
            raise AssertionError('No fresh foreground app hierarchy: '+last+' owner_verified='+str(owned)+' root_package='+str(ns[0].get('package')))
def expect(value,also_usb=False):
    deadline=time.monotonic()+35
    while True:
        ns=app_nodes()
        texts=[n.get('text','') for n in ns]
        main=any(value in t for t in texts)
        usb=any('Non collegato' in t or 'Host assente' in t for t in texts)
        if main and (not also_usb or usb):
            assert not any('Radio GT Italia' in t for t in texts)
            print('PASS UI: '+value,flush=True)
            if also_usb:
                print('PASS UI: real no-tuner USB state in same foreground snapshot',flush=True)
            return
        if time.monotonic()>=deadline:
            print('Observed app texts: '+repr([t for t in texts if t][:20]),flush=True)
            raise AssertionError('Missing UI state: '+value+(' and no-tuner USB' if also_usb else ''))
def tap(value):
    ns=app_nodes()
    matches=[n for n in ns if n.get('package')=='com.archimede.drivedab' and n.get('text')==value and n.get('enabled')=='true' and n.get('clickable')=='true']
    assert matches, 'Missing enabled control: '+value
    bounds=list(map(int,re.findall(r'\d+',matches[-1].get('bounds',''))))
    adb('shell','input','tap',str((bounds[0]+bounds[2])//2),str((bounds[1]+bounds[3])//2))

def control_enabled(ns,label):
    return any(n.get('text')==label and n.get('enabled')=='true' and n.get('clickable')=='true' for n in ns)

def tap_visible_station(names,used):
    ns=app_nodes()
    for name in names:
        if name in used:continue
        for n in ns:
            text=n.get('text','')
            if not text or text.splitlines()[0]!=name or n.get('enabled')!='true':continue
            bounds=list(map(int,re.findall(r'\d+',n.get('bounds',''))))
            if len(bounds)!=4 or bounds[2]-bounds[0]<10 or bounds[3]-bounds[1]<10:continue
            # Catalog rows include a separate country/codec line; do not tap
            # the now-playing title, which could contain the same name.
            if len(text.splitlines())<2:continue
            adb('shell','input','tap',str((bounds[0]+bounds[2])//2),str((bounds[1]+bounds[3])//2))
            return name
    raise AssertionError('No untried real curated station visible')

def wait_playing(seconds):
    deadline=time.monotonic()+seconds
    observed=None
    while time.monotonic()<deadline:
        ns=app_nodes()
        playing=any(n.get('text')=='In riproduzione' for n in ns)
        if playing and not control_enabled(ns,'Play') and control_enabled(ns,'Pausa') and control_enabled(ns,'Stop'):
            if observed is not None and time.monotonic()-observed>=3:return True
            if observed is None:observed=time.monotonic()
        else:observed=None
    return False

def verify_live_internet():
    # Real curated broadcast streams only, no synthetic production data.
    # Bounded fallback between existing stations if a broadcaster is unavailable.
    tap('Impostazioni')
    tap('Radio Internet')
    expect('Pronta — riproduzione manuale')
    expect('stazioni • seleziona, poi Play')
    used=set()
    station=None
    for attempt in range(3):
        name=tap_visible_station(['Radio 105','R101','Radio Bruno','m2o','Radio Capital','Radio Cuore'],used)
        used.add(name)
        expect('Selezione senza avvio')
        ns=app_nodes()
        assert control_enabled(ns,'Play') and not control_enabled(ns,'Pausa'), 'Selection must not autoplay'
        tap('Play')
        if wait_playing(40):
            station=name
            print('PASS real Internet stream sustained Media3 isPlaying: '+station,flush=True)
            break
        ns=app_nodes()
        print('Live stream not confirmed within limit: '+name+' UI='+repr([n.get('text') for n in ns if n.get('text')][:16]),flush=True)
        if control_enabled(app_nodes(),'Stop'):
            tap('Stop')
            expect('Arrestata')
    assert station is not None,'No real Internet stream reached sustained playing state'
    tap('Pausa')
    expect('In pausa — ripresa live manuale')
    ns=app_nodes()
    assert control_enabled(ns,'Play') and not control_enabled(ns,'Pausa'),'Pause did not release live playback'
    tap('Play')
    assert wait_playing(45),'Explicit resume did not restore real live playback'
    tap('Stop')
    expect('Arrestata')
    ns=app_nodes()
    assert control_enabled(ns,'Play') and not control_enabled(ns,'Pausa') and not control_enabled(ns,'Stop'),'Stop did not release playback'
    tap('Torna al DAB+')
    expect('Radio Internet')
    adb('shell','input','keyevent','4')
    expect('Nessuna stazione',also_usb=True)
    print('PASS live stream, pause, explicit resume, stop and return to DAB without tuner',flush=True)

def verify_regression():
    expect('Nessuna stazione',also_usb=True)
    tap('Impostazioni')
    expect('Modalità diurna')
    expect('Offline • 0.2.1-dev')
    tap('Modalità diurna')
    expect('Modalità notturna')
    adb('shell','input','keyevent','4')
    expect('Nessuna stazione')
    tap('Impostazioni')
    tap('Modalità notturna')
    expect('Modalità diurna')
    adb('shell','input','keyevent','4')
    expect('Nessuna stazione')
    tap('Elenco stazioni')
    expect('Nessuna stazione salvata')
    tap('Preferiti')
    expect('Nessun preferito salvato')
    adb('shell','input','keyevent','4')
    expect('Nessuna stazione')
    assert 'com.archimede.drivedab' not in adb('logcat','-d','-b','crash')
    tap('Impostazioni')
    tap('Radio Internet')
    expect('Pronta — riproduzione manuale')
    expect('stazioni • seleziona, poi Play')
    tap('Torna al DAB+')
    expect('Radio Internet')
    adb('shell','input','keyevent','4')
    expect('Nessuna stazione')
    print('PASS: startup, no tuner, day/night, navigation, Internet catalog and no autoplay; no app crash', flush=True)
if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('--phase',choices=('all','regression','live'),default='all')
    args=parser.parse_args()
    try:
        if args.phase in ('all','regression'):verify_regression()
        if args.phase in ('all','live'):verify_live_internet()
    finally:
        print(adb('logcat','-d','-b','crash'))
