import re, subprocess, time, xml.etree.ElementTree as ET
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
def current_focus():
    window=adb('shell','dumpsys','window')
    return next((line.strip() for line in window.splitlines() if 'mCurrentFocus=' in line),'')
def app_nodes():
    # A valid XML can still describe a transient system overlay. Never treat
    # a partially visible app as a completed startup/navigation assertion.
    deadline=time.monotonic()+35
    dismissed=False
    last=''
    while True:
        ns=nodes()
        focus=current_focus()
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
        elif PACKAGE in focus:
            app=[n for n in ns if n.get('package')==PACKAGE]
            if app:
                assert adb('shell','pidof',PACKAGE).strip()
                assert PACKAGE not in adb('logcat','-d','-b','crash')
                return app
        if time.monotonic()>=deadline:
            raise AssertionError('No fresh foreground app hierarchy: '+last)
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
try:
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
finally:
    print(adb('logcat','-d','-b','crash'))
