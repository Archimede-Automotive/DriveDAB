"""Strict raw Android instrumentation result verification."""
import re
def verify_result(returncode,output,mode):
    if mode not in ('engine','network'):
        raise AssertionError('Unknown instrumentation mode')
    codes=re.findall(r'(?m)^INSTRUMENTATION_CODE:\s*(-?\d+)\s*$',output)
    final=re.findall(r'(?m)^PASS G2 (engine|network) probe\s*$',output)
    assert returncode==0, 'ADB failed'
    assert codes==['-1'], 'Missing or invalid final instrumentation result code: '+repr(codes)
    assert final==[mode], 'Missing or ambiguous final test marker'
    assert not re.search(r'(?m)^(?:INSTRUMENTATION_FAILED:|INSTRUMENTATION_ABORTED:|FAIL G2 probe\b)',output), 'Instrumentation reported failure'
