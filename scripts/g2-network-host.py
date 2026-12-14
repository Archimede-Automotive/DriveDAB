"""Bounded host DNS/HTTPS probe. Does not attest Android playback."""
import json,socket,urllib.request,urllib.error,urllib.parse
from pathlib import Path
NAMES=('Radio 105','R101','Radio Bruno','m2o','Radio Capital','Radio Cuore')
class HTTPSOnly(urllib.request.HTTPRedirectHandler):
    def redirect_request(self,req,fp,code,msg,headers,newurl):
        if urllib.parse.urlsplit(newurl).scheme.lower()!='https':
            raise ValueError('Non-HTTPS redirect')
        return super().redirect_request(req,fp,code,msg,headers,newurl)
opener=urllib.request.build_opener(HTTPSOnly())
rows=json.loads(Path('app/src/main/assets/internet-curated.json').read_text())
ok=0;tested=0
for name in NAMES:
    row=next(r for r in rows if r['name']==name)
    url=row['stream'];u=urllib.parse.urlsplit(url)
    assert u.scheme=='https'
    tested+=1
    try:
        dns=socket.getaddrinfo(u.hostname,u.port or 443,type=socket.SOCK_STREAM)
        print(f'HOST DNS {name} {u.hostname} addresses={len(dns)}',flush=True)
    except OSError as e:
        print(f'HOST DNS FAIL {name}: {type(e).__name__}',flush=True);continue
    try:
        with opener.open(urllib.request.Request(url,headers={'User-Agent':'DriveRadio/0.2.1'}),timeout=10) as r:
            data=r.read(1024)
            print(f'HOST HTTPS {name}: status={r.status} type={r.headers.get("Content-Type")} bytes={len(data)}',flush=True)
            if data:ok+=1
    except Exception as e:
        print(f'HOST HTTPS FAIL {name}: {type(e).__name__} status={getattr(e,"code",None)}',flush=True)
print(f'HOST reachability {ok}/{tested} (not Android playback)',flush=True)
raise SystemExit(0 if ok else 1)
