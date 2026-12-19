"""Fit a per-zone prayer-time model to JAKIM e-Solat history (mptwaktusolat/api-waktusolat db.json commits).
Model: standard solar equations (fajr/isha 18 deg, Shafi'i asr, sunrise/sunset 0.833 deg), zone reference
lat/lon, and a per-prayer minute offset, rounded to the minute. Output: zones_fit.json."""
import json, math, datetime, subprocess
import numpy as np
REPO = 'api-waktusolat'
shas = subprocess.run(['git', '-C', REPO, 'log', '--format=%H', '--', 'json/db.json'], capture_output=True, text=True).stdout.split()
data = {}
for s in shas:
    try: d = json.loads(subprocess.run(['git', '-C', REPO, 'show', f'{s}:json/db.json'], capture_output=True, text=True).stdout)['solat']
    except Exception: continue
    for e in d:
        z = e.get('zone')
        for p in e['prayerTime']: data.setdefault(z, {})[p['date']] = p
P = ('fajr', 'syuruk', 'dhuhr', 'asr', 'maghrib', 'isha')
def jd(y, m, d):
    if m <= 2: y -= 1; m += 12
    A = y // 100; B = 2 - A + A // 4
    return int(365.25 * (y + 4716)) + int(30.6001 * (m + 1)) + d + B - 1524.5
def sun(j):
    D = j - 2451545.0
    g = np.radians((357.529 + 0.98560028 * D) % 360); q = (280.459 + 0.98564736 * D) % 360
    L = np.radians((q + 1.915 * np.sin(g) + 0.020 * np.sin(2 * g)) % 360)
    e = np.radians(23.439 - 0.00000036 * D)
    RA = np.degrees(np.arctan2(np.cos(e) * np.sin(L), np.cos(L))) / 15 % 24
    eqt = (q / 15 - RA + 12) % 24 - 12
    return np.arcsin(np.sin(e) * np.sin(L)), eqt
def hm(s): h, m, _ = map(int, s.split(':')); return h * 60 + m
from shapely.geometry import shape
from shapely.ops import unary_union
gj = json.load(open('malaysia.geojson/malaysia.district-jakim.geojson'))
polys = {}
for f in gj['features']:
    c = f['properties'].get('jakim_code')
    if c: polys.setdefault(c, []).append(shape(f['geometry']).buffer(0))
zone_geom = {c: unary_union(v) for c, v in polys.items()}
out = {}
for z, rows in sorted(data.items()):
    ks = sorted(rows, key=lambda x: datetime.datetime.strptime(x, '%d-%b-%Y'))
    days = [datetime.datetime.strptime(k, '%d-%b-%Y').date() for k in ks]
    obs = {p: np.array([hm(rows[k][p]) for k in ks], float) for p in P}
    j = np.array([jd(d.year, d.month, d.day) for d in days]) - 101.7 / 360 + .5
    decl, eqt = sun(j)
    # coarse-to-fine grid over Malaysia
    def model(lat, lon):   # lat, lon: (G,1)
        phi = np.radians(lat)
        dh = (12 + 8 - lon / 15 - eqt) * 60
        def T(alt):
            c = (-np.sin(np.radians(alt)) - np.sin(decl) * np.sin(phi)) / (np.cos(decl) * np.cos(phi))
            return np.degrees(np.arccos(np.clip(c, -1, 1))) / 15 * 60
        asr = -np.degrees(np.arctan(1 / (1 + np.tan(np.abs(phi - decl)))))
        return {'fajr': dh - T(18), 'syuruk': dh - T(0.833), 'dhuhr': dh + 0 * phi, 'asr': dh + T(asr), 'maghrib': dh + T(0.833), 'isha': dh + T(18)}
    def score(lat, lon):
        m = model(lat[:, None], lon[:, None]); tot = 0; best = {}
        for p in P:
            diff = obs[p][None, :] - m[p]                 # official - raw (minutes)
            o = np.round(np.median(diff, axis=1) * 4) / 4  # offset candidate per grid point
            hit = np.mean(np.round(m[p] + o[:, None]) == obs[p][None, :], axis=1)
            tot = tot + hit; best[p] = (o, hit)
        return tot, best
    g = zone_geom.get(z) or zone_geom.get({'KTN03': 'KTN02'}.get(z, ''))
    c = g.representative_point() if g is not None else None
    lon0 = c.x if c is not None else 101.7; latc = c.y if c is not None else 3.0
    good = None
    for it in range(2):
        la = np.arange(latc - 1.5, latc + 1.5 + 1e-9, 0.01)
        tot, best = score(la, np.full_like(la, lon0)); i = int(np.argmax(tot)); lat0 = la[i]
        m = model(np.array([[lat0]]), np.array([[lon0]]))
        offs = {p: float(best[p][0][i]) for p in P}
        errs = {p: np.abs(np.round(m[p][0] + offs[p]) - obs[p]) for p in P}
        bad = np.zeros(len(days), bool)
        for p in P: bad |= errs[p] > 30          # clearly corrupt archive rows (e.g. 12-hour clock)
        if bad.any() and it == 0:
            keep = ~bad; days = [d for d, k in zip(days, keep) if k]
            obs = {p: obs[p][keep] for p in P}; decl = decl[keep]; eqt = eqt[keep]; good = int(bad.sum())
        else: break
    tot = np.array([sum(np.mean(errs[p] == 0) for p in P)])
    err = {p: int(np.max(errs[p])) for p in P}
    lat0 = float(lat0)
    out[z] = {'lat': round(float(lat0), 3), 'lon': round(float(lon0), 3), 'offsets': offs, 'max_err_min': err,
              'exact_pct': round(float(tot[0]) / 6 * 100, 1), 'days': len(days), 'dropped_rows': good or 0,
              'centroid': [round(lon0, 3), round(latc, 3)]}
    print(z, out[z]['lat'], out[z]['lon'], 'exact%', out[z]['exact_pct'], 'max', max(err.values()), 'days', len(days), 'dropped', out[z]['dropped_rows'])
json.dump(out, open('zones_fit.json', 'w'), indent=1)
