#!/usr/bin/env python3
"""Functional geometry check without simulated radio or visual-approval claims."""
import subprocess,time,re,xml.etree.ElementTree as ET
from emulator_focus import ensure_app_focus
PACKAGE='com.archimede.drivedab'
def adb(*args):
    return subprocess.check_output(['adb',*args],text=True,timeout=40).strip()
def tree():
    for _ in range(5):
        try:
            path='/sdcard/dab-night-unified.xml'
            adb('shell','rm','-f',path)
            output=adb('shell','uiautomator','dump',path)
            if 'ERROR:' in output: continue
            raw=adb('exec-out','cat',path)
            root=ET.fromstring(raw)
            ns=list(root.iter('node'))
            if root.tag!='hierarchy' or not ns: continue
            if any(n.get('text')=='Nessuna stazione' for n in ns):return ns
        except (subprocess.SubprocessError,ET.ParseError):pass
        time.sleep(2)
    raise AssertionError('Night player unavailable')
def bounds(n):return tuple(map(int,re.findall(r'\d+',n.get('bounds',''))))
def verify(w,h):
    adb('shell','wm','size',f'{w}x{h}')
    adb('shell','am','force-stop',PACKAGE)
    print(adb('shell','am','start','-W','-n',PACKAGE+'/.MainActivity'),flush=True)
    ensure_app_focus()
    time.sleep(2)
    ns=tree()
    slots=[]
    for i in range(1,6):
        match=[n for n in ns if n.get('content-desc')==f'Slot preferito vuoto {i}']
        assert len(match)==1, f'Missing or duplicate slot {i}'
        x0,y0,x1,y1=bounds(match[0])
        assert 0<=x0<x1<=w and 0<=y0<y1<=h and y1-y0>=96, f'Clipped slot {i}'
        slots.append((x0,y0,x1,y1))
    assert all(a[2]<=b[0] for a,b in zip(slots,slots[1:])), 'Overlapping favorites'
    assert len({(a[1],a[3]) for a in slots})==1, 'Uneven slot row'
    dock=[]
    for label in ('Elenco stazioni','Preferiti','Scansione','Impostazioni'):
        matches=[n for n in ns if n.get('text')==label and n.get('class')=='android.widget.Button']
        assert matches,label
        rect=max(map(bounds,matches),key=lambda b:b[1])
        assert rect[1]>=slots[0][3] and 0<=rect[0]<rect[2]<=w and rect[1]<rect[3]<=h,label
        dock.append(rect)
    assert all(a[2]<=b[0] for a,b in zip(dock,dock[1:])), 'Overlapping dock'
    # A tall portrait must use the available height, not letterbox the old canvas.
    def node(desc):
        matches=[n for n in ns if n.get('package')==PACKAGE and n.get('content-desc')==desc]
        assert len(matches)==1, 'Missing or duplicate accessible control: '+desc
        return matches[0]
    header=bounds(node('DriveDAB, torna al player'))
    assert header[1]<=h*.06 and min(r[3] for r in dock)>=h*.94, 'Vertical letterbox or clipped dock'
    left=node('Stazione precedente non disponibile')
    right=node('Stazione successiva non disponibile')
    center=node('Riproduzione non disponibile')
    a,b,c=bounds(left),bounds(right),bounds(center)
    assert a[1:4:2]==b[1:4:2], 'Previous/next vertical alignment'
    assert abs((a[2]-a[0])-(b[2]-b[0]))<=1, 'Previous/next width'
    assert abs(a[0]+a[2]+b[0]+b[2]-2*(c[0]+c[2]))<=4, 'Playback symmetry'
    assert abs((c[2]-c[0])-(c[3]-c[1]))<=2, 'Circular control distorted'
    assert a[2]<=c[0] and c[2]<=b[0], 'Playback touch areas overlap'
    assert all(n.get('enabled')=='false' for n in (left,right,center)), 'Unsupported tuner controls enabled'
    assert max(r[2]-r[0] for r in slots)-min(r[2]-r[0] for r in slots)<=2, 'Unequal favorite touch widths'
    assert all(node('Slot preferito vuoto '+str(i)).get('enabled')=='false' for i in range(1,6)), 'Empty favorite enabled'
    assert not any(any(demo in n.get('text','') for demo in ('Radio GT Italia','GT Drive Show','Archimede DAB','DATI DIMOSTRATIVI','128 kbit/s','26 dB')) for n in ns)
    assert adb('shell','pidof',PACKAGE)
    assert PACKAGE not in adb('logcat','-d','-b','crash')
    mem=adb('shell','dumpsys','meminfo',PACKAGE)
    pss=re.search(r'TOTAL PSS:\s*(\d+)',mem)
    print(f'PASS {w}x{h}: five complete slots, four dock controls, no overlap or crash; total PSS kB: {pss.group(1) if pss else "unavailable"}',flush=True)
verify(720,1280)
verify(720,1600)
adb('shell','wm','size','720x1280')
