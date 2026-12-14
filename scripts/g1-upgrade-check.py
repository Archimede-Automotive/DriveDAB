"""Emulator-only fixture: actual legacy prefs survive upgrade and G1 startup."""
import json, os, shlex, subprocess, sys, xml.etree.ElementTree as ET
from pathlib import Path
PACKAGE="com.archimede.drivedab"
PREF="shared_prefs/radio_local.xml"
NEW_PREF="shared_prefs/drive_sources_g1.xml"
WORK=Path(os.environ["RUNNER_TEMP"])/"g1-upgrade-fixture"
STATION={"ecc":"E1","eid":"A123","sid":"B456","cid":"0","name":"G1 CI fixture","ensemble":"G1 test ensemble"}
CAT={"stations":[STATION],"favorites":["E1:A123:B456:0"]}
NEW={"schema":1,"entries":[{"id":"INTERNET_RADIO:fixture","fields":{"name":"G1 test only"}}],"favorites":["INTERNET_RADIO:fixture"],"last":{"INTERNET_RADIO":"INTERNET_RADIO:fixture"},"imported":{}}
def shell_run_as(command, data=None, check=True):
    return subprocess.run(["adb","shell",f"run-as {PACKAGE} sh -c {shlex.quote(command)}"],input=data,stdout=subprocess.PIPE,stderr=subprocess.PIPE,check=check,timeout=30)
def read(path):
    r=shell_run_as("cat "+shlex.quote(path))
    return r.stdout
def write(path, data):
    shell_run_as("mkdir -p shared_prefs && cat > "+shlex.quote(path),data)
def xml_with(raw,key,value):
    root=ET.fromstring(raw) if raw else ET.Element("map")
    for item in list(root):
        if item.get("name")==key:root.remove(item)
    ET.SubElement(root,"string",{"name":key}).text=json.dumps(value,separators=(",",":"))
    return ET.tostring(root,encoding="utf-8",xml_declaration=True)
def stop():
    subprocess.run(["adb","shell","am","force-stop",PACKAGE],check=True,timeout=30)
def backup(path,name):
    r=shell_run_as("if test -f "+shlex.quote(path)+"; then cat "+shlex.quote(path)+"; fi")
    if r.stdout:(WORK/name).write_bytes(r.stdout)
    return r.stdout
def restore(path,name):
    if (WORK/name).exists():write(path,(WORK/name).read_bytes())
    else:shell_run_as("rm -f "+shlex.quote(path))
def pref(path,key):
    root=ET.fromstring(read(path))
    n=next(n for n in root if n.get("name")==key)
    return json.loads(n.text)
mode=sys.argv[1]
if mode=="seed":
    stop();WORK.mkdir(exist_ok=False)
    raw=backup(PREF,"legacy.xml")
    new_raw=backup(NEW_PREF,"new.xml")
    write(PREF,xml_with(raw,"catalog",CAT))
    write(NEW_PREF,xml_with(new_raw,"catalog_v1",NEW))
    assert pref(PREF,"catalog")==CAT and pref(NEW_PREF,"catalog_v1")==NEW
    print("PASS emulator-only legacy catalog, favorite and G1 schema fixture seeded")
elif mode=="verify":
    assert pref(PREF,"catalog")==CAT,"Legacy station/favorite lost or changed"
    assert pref(NEW_PREF,"catalog_v1")==NEW,"G1 catalog/last selection changed"
    print("PASS signed upgrade and startup preserved station, favorite, source catalog and last selection")
elif mode=="restore":
    stop();restore(PREF,"legacy.xml");restore(NEW_PREF,"new.xml")
    print("PASS emulator fixture removed; original test preferences restored")
else:raise ValueError("mode")
