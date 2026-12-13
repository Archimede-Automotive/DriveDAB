import re, subprocess, time, xml.etree.ElementTree as ET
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
        if any(n.get('package')=='com.archimede.drivedab' and value in n.get('text','') for n in ns):
            break
        if any(n.get('package')=='android' and n.get('text')=='Viewing full screen' for n in ns):
            focus=adb('shell','dumpsys','window')
            buttons=[n for n in ns if n.get('package')=='android' and n.get('text')=='Got it' and n.get('enabled')=='true' and n.get('clickable')=='true']
            if 'ImmersiveModeConfirmation' in next((line for line in focus.splitlines() if 'mCurrentFocus=' in line),'') and len(buttons)==1:
                x1,y1,x2,y2=map(int,re.findall(r'\d+',buttons[0].get('bounds','')))
                adb('shell','input','tap',str((x1+x2)//2),str((y1+y2)//2))
        if time.monotonic()>=deadline:
            print(repr([(n.get('package'),n.get('text'),n.get('bounds')) for n in ns]),flush=True)
            print(adb('shell','dumpsys','window'),flush=True)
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
    expect('Nessuna stazione')
    assert any('Non collegato' in n.get('text','') or 'Host assente' in n.get('text','') for n in nodes())
    tap('Impostazioni')
    expect('Modalità diurna')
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
    print('PASS: startup, no tuner, day/night, navigation; no app crash', flush=True)
finally:
    print(adb('logcat','-d','-b','crash'))
