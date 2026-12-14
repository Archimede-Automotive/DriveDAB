"""Window ownership, independent of the human-readable Android window title."""
import re

def focused_owner(dump, package, uid):
    focus=next((line.strip() for line in dump.splitlines() if 'mCurrentFocus=' in line),'')
    token=re.search(r'mCurrentFocus=Window\{([0-9a-fA-F]+)\b',focus)
    if token is None:
        return focus,False
    starts=list(re.finditer(r'(?m)^\s*Window #\d+ Window\{([0-9a-fA-F]+)\b[^\n]*\}:\s*$',dump))
    matches=[i for i,m in enumerate(starts) if m.group(1)==token.group(1)]
    if len(matches)!=1:
        return focus,False
    i=matches[0]
    block=dump[starts[i].end():starts[i+1].start() if i+1<len(starts) else len(dump)]
    owners=re.findall(r'\bmOwnerUid=(\d+)\b[^\n]*\bpackage=([A-Za-z0-9_.]+)\b',block)
    return focus,owners==[(str(uid),package)]

def package_uid(output, package):
    matches=re.findall(r'(?m)^package:'+re.escape(package)+r'\s+uid:(\d+)\s*$',output)
    if len(matches)!=1:
        raise AssertionError("Package UID not uniquely resolved")
    return int(matches[0])
