"""Fail-closed GT raster integrity and independent AAPT2 provenance.
Baseline raster paths/bytes are immutable. Added rasters must be the exact
notification resource set observed in G2 and match independently compiled bytes
from the actual, hashed AndroidX runtime AARs (including nine-patch metadata).
"""
import sys, os, zipfile, hashlib, json, re, subprocess, tempfile, struct
from pathlib import Path, PurePosixPath

AAPT_VERSION="8.7.3-12006047"
EXPECTED={f"res/drawable-{density}-v4/{name}"
    for density in ("hdpi","mdpi","xhdpi")
    for name in ("notification_bg_low_normal.9.png","notification_bg_low_pressed.9.png",
                 "notification_bg_normal.9.png","notification_bg_normal_pressed.9.png",
                 "notify_panel_notification_icon_bg.png")}
CACHE=Path(os.environ.get("GRADLE_USER_HOME",str(Path.home()/".gradle")))/"caches/modules-2/files-2.1"

def sha(data):
    return hashlib.sha256(data).hexdigest()

def rasters(z):
    names=[n for n in z.namelist() if n.startswith("res/") and n.lower().endswith((".png",".webp",".jpg"))]
    assert len(names)==len(set(names)), "Duplicate raster archive entries"
    return {n:sha(z.read(n)) for n in names}

def key(name):
    p=PurePosixPath(name)
    return (re.sub(r"-v[0-9]+$", "",p.parent.name),p.name)

def describe(data):
    if data.startswith(b"\x89PNG\r\n\x1a\n") and len(data)>=24:
        w,h=struct.unpack(">II",data[16:24])
        chunks=[];p=8
        while p+12<=len(data):
            size=struct.unpack(">I",data[p:p+4])[0]
            if p+size+12>len(data):break
            tag=data[p+4:p+8]
            if tag in (b"npTc",b"npLb",b"npOl"):
                chunks.append(tag.decode()+":"+sha(data[p+8:p+8+size])[:16])
            p+=size+12
        return f"{w}x{h} sha256={sha(data)} chunks={chunks}"
    return "sha256="+sha(data)

def dependency_sources(manifest):
    rows=json.loads(Path(manifest).read_text())
    out={}
    for row in rows:
        group,name,version=row["group"],row["name"],row["version"]
        assert group.startswith("androidx."),"Unexpected non-AndroidX provenance"
        path=Path(row["path"]).resolve()
        cache=CACHE/group/name/version
        assert path.is_relative_to(cache.resolve()) and path.suffix==".aar","Unexpected AAR provenance path"
        assert sha(path.read_bytes())==row["sha256"],"Resolved AAR hash changed"
        with zipfile.ZipFile(path) as a:
            for n in rasters(a):
                out.setdefault(key(n),[]).append((path,n,group+":"+name+":"+version))
    return out

def run(args):
    result=subprocess.run([str(x) for x in args],capture_output=True,text=True,timeout=60)
    if result.returncode:
        raise AssertionError("AAPT2 command failed: "+str(args[1])+" "+(result.stderr or result.stdout)[-1200:])
    # AAPT2 version writes its version to stderr on supported builds.
    return '\n'.join((result.stdout,result.stderr)).strip()

def compiler(work):
    root=CACHE/"com.android.tools.build"/"aapt2"/AAPT_VERSION
    jars=sorted(root.glob("*/aapt2-"+AAPT_VERSION+"-linux.jar"))
    assert jars,"Exact AGP AAPT2 Maven artifact missing after assemble"
    hashes={sha(p.read_bytes()) for p in jars}
    assert len(hashes)==1,"Ambiguous AAPT2 compiler artifact"
    binary=work/"aapt2"
    with zipfile.ZipFile(jars[0]) as z:
        binary.write_bytes(z.read("aapt2"))
    binary.chmod(0o700)
    version=run([binary,"version"])
    assert "12006047" in version, "Unexpected AAPT2 version: "+version
    print("AAPT2 reference compiler "+version+" jar SHA-256 "+next(iter(hashes)),flush=True)
    return binary

def reference(binary,work,member,original,no_crunch):
    p=PurePosixPath(member)
    assert len(p.parts)==3 and p.parts[0]=="res","Unexpected source resource path"
    with tempfile.TemporaryDirectory(dir=work) as directory:
        folder=Path(directory)
        res=folder/"res";source=res/p.parent.name/p.name
        source.parent.mkdir(parents=True)
        source.write_bytes(original)
        manifest=folder/"AndroidManifest.xml"
        manifest.write_text('<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.archimede.rasterproof"><application/></manifest>')
        compiled=folder/"compiled.zip";apk=folder/"proof.apk"
        cmd=[binary,"compile","--dir",res,"-o",compiled]
        if no_crunch:cmd.append("--no-crunch")
        run(cmd)
        run([binary,"link","-I",Path(os.environ["ANDROID_HOME"])/"platforms/android-35/android.jar","--manifest",manifest,"--min-sdk-version","26","--target-sdk-version","35","-o",apk,compiled])
        with zipfile.ZipFile(apk) as z:
            matching=[n for n in rasters(z) if key(n)==key(member)]
            assert len(matching)==1,"Reference resource not uniquely linked: "+member
            return z.read(matching[0])

with zipfile.ZipFile(sys.argv[1]) as za,zipfile.ZipFile(sys.argv[2]) as zb:
    old,new=map(rasters,(za,zb))
    skin=[n for n in old if "dab_unified_night" in PurePosixPath(n).name]
    assert len(skin)==1,"Signed baseline skin not found"
    missing=sorted(old.keys()-new.keys())
    changed=sorted(n for n in old.keys()&new.keys() if old[n]!=new[n])
    added=sorted(new.keys()-old.keys())
    print("Raster diff: missing="+str(missing)+", changed="+str(changed)+", added="+str(added),flush=True)
    assert not missing and not changed,"Frozen baseline raster removed or changed"
    assert set(added)==EXPECTED,"Unexpected added raster inventory"
    assert len(sys.argv)==4,"No resolved AAR evidence"
    sources=dependency_sources(sys.argv[3])
    with tempfile.TemporaryDirectory() as temp:
        work=Path(temp);binary=compiler(work)
        for n in added:
            data=zb.read(n);proven=None
            candidates=sources.get(key(n),[])
            assert candidates,"No exact resource name/qualifier in resolved AARs: "+n
            print("Checking "+n+" "+describe(data)+" candidates="+str(len(candidates)),flush=True)
            for path,member,coordinate in candidates:
                with zipfile.ZipFile(path) as src:
                    original=src.read(member)
                print("Source "+coordinate+"/"+member+" "+describe(original),flush=True)
                modes=[False] if n.endswith(".9.png") else [False,True]
                for no_crunch in modes:
                    compiled=reference(binary,work,member,original,no_crunch)
                    print("Reference "+("no-crunch" if no_crunch else "crunch")+" "+describe(compiled),flush=True)
                    if data==compiled:
                        proven=(coordinate,member);break
                if proven is not None:break
            assert proven is not None,"Unproven added raster after exact AAPT2 reconstruction: "+n
            print("PASS exact dependency raster "+n+" from "+proven[0]+"/"+proven[1],flush=True)
    print("PASS frozen skin SHA-256 "+old[skin[0]]+" and all "+str(len(old))+" baseline raster resources byte-identical; "+str(len(added))+" exact AAPT2 dependency additions",flush=True)
