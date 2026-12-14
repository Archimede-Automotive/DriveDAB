"""Frozen GT integrity gate, extended only for resolved dependency raster additions.
All baseline raster paths and SHA-256 values must remain identical.
Every new raster must match a raster from an exact, resolved AndroidX runtime AAR.
No arbitrary application resource additions or changes are permitted.
"""
import sys, zipfile, hashlib, json, re, subprocess, tempfile
from pathlib import Path, PurePosixPath

def rasters(z):
    names=[n for n in z.namelist() if n.startswith("res/") and n.lower().endswith((".png",".webp",".jpg"))]
    assert len(names)==len(set(names)), "Duplicate raster archive entries"
    return {n:hashlib.sha256(z.read(n)).hexdigest() for n in names}

def resource_key(name):
    # AAPT adds a minimum platform qualifier (e.g. hdpi-v4). Keep all other
    # qualifiers and filename identical; decoded pixels must also match.
    p=PurePosixPath(name)
    return (re.sub(r"-v[0-9]+$", "",p.parent.name),p.name)

def dependency_sources(manifest):
    rows=json.loads(Path(manifest).read_text())
    out={}
    for row in rows:
        group,name,version=row["group"],row["name"],row["version"]
        if not group.startswith("androidx."):
            continue
        path=Path(row["path"]).resolve()
        cache=Path.home()/".gradle/caches/modules-2/files-2.1"/group/name/version
        assert path.is_relative_to(cache.resolve()) and path.suffix==".aar","Unexpected AAR provenance path"
        assert hashlib.sha256(path.read_bytes()).hexdigest()==row["sha256"],"Resolved AAR hash changed"
        with zipfile.ZipFile(path) as a:
            for n in rasters(a):
                out.setdefault(resource_key(n),[]).append((path,n,group+":"+name+":"+version))
    return out

def pixel_equal(packaged,original,n,work):
    (work/"packaged.png").write_bytes(packaged)
    (work/"original.png").write_bytes(original)
    result=subprocess.run(["java","-cp",str(work),"RasterCompare",str(work/"packaged.png"),str(work/"original.png"),str(n.endswith(".9.png")).lower()],capture_output=True,timeout=15)
    return result.returncode==0

with zipfile.ZipFile(sys.argv[1]) as za,zipfile.ZipFile(sys.argv[2]) as zb:
    old,new=map(rasters,(za,zb))
    skin=[n for n in old if "dab_unified_night" in PurePosixPath(n).name]
    assert len(skin)==1,"Signed baseline skin not found"
    missing=sorted(old.keys()-new.keys())
    changed=sorted(n for n in old.keys()&new.keys() if old[n]!=new[n])
    added=sorted(new.keys()-old.keys())
    print("Raster diff: missing="+str(missing)+", changed="+str(changed)+", added="+str(added),flush=True)
    assert not missing and not changed,"Frozen baseline raster removed or changed"
    if added:
        assert len(sys.argv)==4,"No resolved AAR evidence for additions"
        sources=dependency_sources(sys.argv[3])
        with tempfile.TemporaryDirectory() as temp:
            work=Path(temp)
            subprocess.run(["javac","-d",str(work),"scripts/RasterCompare.java"],check=True,timeout=30)
            for n in added:
                data=zb.read(n)
                proven=None
                for path,member,coordinate in sources.get(resource_key(n),[]):
                    with zipfile.ZipFile(path) as src:
                        original=src.read(member)
                    if data==original or pixel_equal(data,original,member,work):
                        proven=(coordinate,member);break
                assert proven is not None,"Unproven added raster: "+n
                print("PASS dependency raster "+n+" from "+proven[0]+"/"+proven[1],flush=True)
    print("PASS frozen skin SHA-256 "+old[skin[0]]+" and all "+str(len(old))+" baseline raster resources byte-identical; "+str(len(added))+" verified dependency additions",flush=True)
