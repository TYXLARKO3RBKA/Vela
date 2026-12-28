#!/usr/bin/env python3
"""Rebuilds app/src/main/assets/geoip.dat and geosite.dat from public sources.

  python3 tools/geo.py FOLDER

FOLDER holds delegated-*-extended-latest of the five regional registries
(https://ftp.ripe.net/pub/stats/) and dlc.dat with dlc.dat.sha256sum
(https://github.com/v2fly/domain-list-community/releases, MIT).
geoip.dat tells where a range is registered, not where the server stands."""
import glob, hashlib, ipaddress, sys
from pathlib import Path

src = Path(sys.argv[1])
dst = Path(__file__).resolve().parents[1] / 'app/src/main/assets'

def varint(n):
    out = bytearray()
    while n > 127:
        out.append(n & 127 | 128)
        n >>= 7
    out.append(n)
    return bytes(out)

def field(number, data):
    return varint(number << 3 | 2) + varint(len(data)) + data

nets = {}
files = sorted(glob.glob(str(src / 'delegated-*-extended-latest')))
if len(files) != 5:
    raise SystemExit('Five registry files are needed')
for name in files:
    rows = 0
    for line in open(name, encoding='utf-8', errors='replace'):
        p = line.rstrip('\n').split('|')
        if len(p) < 7 or p[2] not in ('ipv4', 'ipv6') or p[6] not in ('allocated', 'assigned'):
            continue
        code = p[1].upper()
        if len(code) != 2 or not code.isalpha() or code == 'ZZ':
            continue
        rows += 1
        if p[2] == 'ipv4':
            a = ipaddress.IPv4Address(p[3])
            found = ipaddress.summarize_address_range(a, a + int(p[4]) - 1)
        else:
            found = [ipaddress.IPv6Network(p[3] + '/' + p[4])]
        nets.setdefault(code, ([], []))[p[2] == 'ipv6'].extend(found)
    if rows < 1000:
        raise SystemExit('Incomplete ' + name)
nets['PRIVATE'] = ([ipaddress.ip_network(n) for n in ('10.0.0.0/8', '100.64.0.0/10', '127.0.0.0/8', '169.254.0.0/16', '172.16.0.0/12', '192.168.0.0/16')],
                   [ipaddress.ip_network(n) for n in ('::1/128', 'fc00::/7', 'fe80::/10')])
out = bytearray()
for code in sorted(nets):
    entry = bytearray(field(1, code.encode()))
    for family in nets[code]:
        for n in ipaddress.collapse_addresses(family):
            entry += field(2, field(1, n.network_address.packed) + (b'\x10' + varint(n.prefixlen) if n.prefixlen else b''))
    out += field(1, bytes(entry))
sites = (src / 'dlc.dat').read_bytes()
if hashlib.sha256(sites).hexdigest() != (src / 'dlc.dat.sha256sum').read_text().split()[0]:
    raise SystemExit('dlc.dat does not match its checksum')
for name, data in (('geoip.dat', bytes(out)), ('geosite.dat', sites)):
    (dst / name).write_bytes(data)
    print(name, len(data), hashlib.sha256(data).hexdigest())
print(len(nets), 'countries, RU', sum(1 for f in nets['RU'] for _ in ipaddress.collapse_addresses(f)))
