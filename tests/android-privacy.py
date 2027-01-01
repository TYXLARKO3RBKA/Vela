"""Enforce the Android client's no-log policy on compiled app code, before D8."""
from pathlib import Path
import re
import subprocess
import sys

classes = Path(sys.argv[1])
client = classes / 'io/vela/client'
files = sorted(client.rglob('*.class'))
if not (client / 'Vault.class').is_file() or not (client / 'Tunnel.class').is_file():
    sys.exit('Expected compiled Vela Android classes')
# Inspect bytecode instead of matching comments, error messages or imports.
# Only direct calls and field references are checked.
forbidden = re.compile(
    r'\b(?:android/util/Log|java/util/logging/Logger)\.'
    r'|java/lang/System\.(?:out|err):|\.printStackTrace:'
    r'|android/net/VpnService\$Builder\.(?:allowBypass|allowFamily|excludeRoute):')
for start in range(0, len(files), 80):
    batch = files[start:start+80]
    listing = subprocess.check_output(['javap', '-p', '-c', '-constants', *batch], text=True)
    for line in listing.splitlines():
        if re.search(r'// (?:Method|InterfaceMethod|Field) ', line) and forbidden.search(line):
            sys.exit('Unexpected logging or VPN bypass instruction: ' + line.strip())
print('PASS Android logging and VPN builder policy:', len(files), 'classes')
