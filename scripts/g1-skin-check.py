"""Compare actual packaged GT skin and raster icons with the signed baseline."""
import sys, zipfile, hashlib
from pathlib import PurePosixPath
def images(path):
    with zipfile.ZipFile(path) as z:
        names=[n for n in z.namelist() if n.startswith("res/") and n.lower().endswith((".png",".webp",".jpg"))]
        return {n:hashlib.sha256(z.read(n)).hexdigest() for n in names}
old,new=map(images,sys.argv[1:3])
skin=[n for n in old if "dab_unified_night" in PurePosixPath(n).name]
assert len(skin)==1,"Signed baseline skin not found"
assert old==new,"Packaged raster asset set or bytes changed"
print("PASS frozen skin SHA-256 "+old[skin[0]]+" and all "+str(len(old))+" raster resources identical")
