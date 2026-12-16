"""Verify the initial real app foreground using the existing ownership gate."""
import importlib.util
from pathlib import Path
spec=importlib.util.spec_from_file_location('g2_smoke',Path(__file__).with_name('smoke-test.py'))
smoke=importlib.util.module_from_spec(spec)
spec.loader.exec_module(smoke)
smoke.expect('Nessuna stazione',also_usb=True)
print('PASS PCM setup: initial app owner and no-tuner state verified before instrumentation',flush=True)
