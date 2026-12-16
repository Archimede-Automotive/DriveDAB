"""Run independent diagnostics; never turn a failed stage into a pass."""
import argparse,subprocess,sys
from g2_instrumentation import verify_result
def run(*args,timeout=240):
    return subprocess.run(args,timeout=timeout,check=True)
results={}
def stage(name,fn):
    try:
        fn();results[name]='PASS'
    except Exception as e:
        results[name]='FAIL: '+str(e)[:250]
    print('G2 DIAGNOSTIC '+name+' '+results[name],flush=True)
def adb(*args):run('adb',*args,timeout=45)
def launch():
    adb('shell','am','force-stop','com.archimede.drivedab')
    adb('shell','am','start','-W','-n','com.archimede.drivedab/.MainActivity')
    run('python3','scripts/emulator_focus.py',timeout=90)
def instrumentation(mode):
    if mode=='engine':
        # Complete first-launch fullscreen education before instrumentation restarts the app.
        launch()
        run('python3','scripts/g2-pcm-focus-prep.py',timeout=150)
    p=subprocess.run(['adb','shell','am','instrument','-w','-r','-e','mode',mode,'com.archimede.drivedab.test/com.archimede.drivedab.qa.G2Probe'],capture_output=True,text=True,timeout=240)
    print(p.stdout,flush=True)
    if p.stderr:print(p.stderr[-500:],flush=True)
    verify_result(p.returncode,p.stdout,mode)
def persistence():
    launch()
    run('python3','scripts/g1-upgrade-check.py','seed')
    launch()
    run('python3','scripts/g1-upgrade-check.py','verify')
    run('python3','scripts/g1-upgrade-check.py','restore')
    launch()
def regression():
    launch()
    run('python3','scripts/smoke-test.py','--phase','regression',timeout=240)
def geometry():
    launch()
    run('python3','scripts/night-unified-check.py',timeout=240)
def live():
    launch()
    run('python3','scripts/smoke-test.py','--phase','live',timeout=300)
if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('--phase',choices=('all','probes','pcm'),default='all')
    args=parser.parse_args()
    adb('shell','wm','size','720x1280')
    adb('shell','wm','density','320')
    adb('install','app/build/outputs/apk/debug/app-debug.apk')
    adb('install','app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk')
    adb('logcat','-c')
    if args.phase=='all':
        stage('local_persistence_restart_not_signed_upgrade',persistence)
        stage('application_regression',regression)
        stage('DAB_geometry',geometry)
    stage('Media3_deterministic_local_audio',lambda:instrumentation('engine'))
    if args.phase=='all':
        stage('runner_DNS_HTTPS',lambda:run('python3','scripts/g2-network-host.py',timeout=120))
    if args.phase!='pcm':
        stage('emulator_DNS_Media3_HTTP',lambda:instrumentation('network'))
    if args.phase=='all':
        stage('real_stream_UI',live)
    print('G2 DIAGNOSTIC RESULTS '+repr(results),flush=True)
    raise SystemExit(0 if results and all(v=='PASS' for v in results.values()) else 1)
