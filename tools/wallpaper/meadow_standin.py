"""Stand-in Fairy Meadows scene, drawn from noise: Nanga Parbat behind pine forest and a green
meadow. Made from scratch so it can ship until a real photo replaces it. Writes 8 looks
(full frame + front layer with the sky cut out) and two shade layers, 1080 x 2337."""
import numpy as np, os, sys
from PIL import Image, ImageFilter

W, H = 1080, 2337
OUT = sys.argv[1] if len(sys.argv) > 1 else 'keys/'
rng = np.random.default_rng(7)
yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)

def _box(a, r, axis):
    if r < 1: return a
    pad = [(0, 0)] * a.ndim; pad[axis] = (r + 1, r)
    c = np.cumsum(np.pad(a, pad, mode='edge'), axis=axis, dtype=np.float64)
    n = a.shape[axis]
    hi = np.take(c, np.arange(2 * r + 1, 2 * r + 1 + n), axis=axis)
    lo = np.take(c, np.arange(0, n), axis=axis)
    return ((hi - lo) / (2 * r + 1)).astype(np.float32)

def blur(a, r):
    """About a Gaussian blur of radius r, as three box blurs each way."""
    b = max(1, int(round(r * 0.8))) if r >= 0.5 else 0
    a = a.astype(np.float32)
    for _ in range(3):
        a = _box(_box(a, b, 0), b, 1)
    return a

def noise2(w, h, scale, octaves=5, seed=0):
    g = np.random.default_rng(seed)
    out = np.zeros((h, w), np.float32); amp = 1.0; total = 0
    for o in range(octaves):
        cw, ch = max(2, int(w / scale * 2 ** o)), max(2, int(h / scale * 2 ** o))
        grid = g.random((ch, cw)).astype(np.float32)
        up = np.asarray(Image.fromarray(grid, 'F').resize((w, h), Image.BICUBIC), np.float32)
        out += up * amp; total += amp; amp *= 0.5
    return out / total

def noise1(n, scale, octaves=6, seed=0):
    return noise2(n, 2, scale, octaves, seed)[0]

def lerp(a, b, t): return a + (b - a) * t
def sstep(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t)

x = np.arange(W, dtype=np.float32)
# ---- Nanga Parbat: a broad massif with a summit left of centre and a long shoulder.
peak = 1120 + 300 * (np.abs(x - 470) / 560) ** 1.15
peak = np.minimum(peak, 1230 + 220 * (np.abs(x - 860) / 420) ** 1.2)
peak += (noise1(W, 90, 6, 1) - 0.5) * 110 + (noise1(W, 25, 4, 2) - 0.5) * 30
mtn = yy >= peak[None, :]
# ridgelines run down from the summit: use a heightmap to light faces.
# gullies: noise stretched downhill, so ridges and couloirs run from the summit.
gully = np.asarray(Image.fromarray(noise2(W, H // 6, 18, 5, 3), 'F').resize((W, H), Image.BICUBIC), np.float32)
hm = (gully - 0.5) * 1.2 + (noise2(W, H, 160, 6, 4) - 0.5) * 0.6
gx = np.clip(np.gradient(blur(hm, 2), axis=1) * 90, -1, 1)
snowline = 1420 + (noise1(W, 70, 5, 5) - 0.5) * 160
snowy = (snowline[None, :] + (noise2(W, H, 30, 4, 6) - 0.5) * 160 + (gully - 0.5) * 380) - yy
snow = (snowy > 0) & mtn
sw = np.clip(snowy / 60 + 0.5, 0, 1)[..., None]
rock = np.array([0.33, 0.34, 0.40]); snowc = np.array([0.93, 0.95, 0.99])
mcol = lerp(rock, snowc, sw) * (1 + gx[..., None] * 0.28)
mcol *= (0.9 + 0.2 * noise2(W, H, 12, 3, 8))[..., None]
haze = sstep(1200, 1750, yy)[..., None] * 0.35
mcol = lerp(mcol, np.array([0.70, 0.80, 0.92]), haze)

# ---- forest ridges of pines
def pine_ridge(base, height, density, seed, dark):
    g = np.random.default_rng(seed)
    line = base + (noise1(W, 140, 5, seed) - 0.5) * 90
    m = yy >= line[None, :]
    for _ in range(density):
        cx = g.uniform(0, W); h = g.uniform(0.6, 1.0) * height; w = h * g.uniform(0.22, 0.3)
        top = line[int(min(W - 1, max(0, cx)))] - h
        tri = (yy >= top) & (np.abs(xx - cx) <= (yy - top) / h * w / 2) & (yy <= top + h + 6)
        m |= tri
    col = np.array(dark) * (0.85 + 0.3 * noise2(W, H, 8, 3, seed + 50))[..., None]
    return m, col
f1, c1 = pine_ridge(1560, 170, 260, 11, [0.10, 0.22, 0.14])
f2, c2 = pine_ridge(1700, 230, 200, 12, [0.07, 0.17, 0.10])

# ---- the meadow: bright rolling grass
mline = 1830 + 70 * np.sin(x / W * 2.4 + 0.6) + (noise1(W, 200, 4, 13) - 0.5) * 50
meadow = yy >= mline[None, :]
t = sstep(1800, H, yy)[..., None]
gcol = lerp(np.array([0.42, 0.66, 0.20]), np.array([0.25, 0.52, 0.10]), t)
gcol *= (0.92 + 0.16 * noise2(W, H, 30, 4, 14))[..., None]
gcol *= (0.94 + 0.12 * noise2(W, H, 60, 3, 15))[..., None]
gcol *= (0.9 + 0.2 * (noise2(W * 4, H, 4, 2, 16)[:, ::4]))[..., None]  # blades

# ---- huts at the meadow's edge (they light up at night)
huts = []
hm_mask = np.zeros((H, W), bool)
for cx in [150, 300, 820, 940]:
    by = int(mline[cx]) + 10; w, h = 46, 28
    body = (np.abs(xx - cx) < w / 2) & (yy > by - h) & (yy < by)
    roof = (yy <= by - h) & (yy > by - h - 22) & (np.abs(xx - cx) < (yy - (by - h - 22)) / 22 * (w / 2 + 6))
    hm_mask |= body | roof
    huts.append((cx, by - h / 2))
hutcol = np.where(((yy % 9) < 1)[..., None], np.array([0.28, 0.18, 0.10]), np.array([0.46, 0.31, 0.18]))

# ---- compose the foreground
fg = np.zeros((H, W, 3), np.float32)
alpha = np.zeros((H, W), np.float32)
for m, c in [(mtn, mcol), (f1, c1), (f2, c2), (meadow, gcol), (hm_mask, hutcol)]:
    fg = np.where(m[..., None], c, fg); alpha = np.maximum(alpha, m)
alpha = blur(alpha, 0.8)
A = 1 - alpha  # sky share

# ---- skies
clouds = np.clip((noise2(W, H, 260, 6, 21) - 0.52) * 3.2, 0, 1) * sstep(0, 900, yy) * (1 - sstep(900, 1500, yy))
rs = np.random.default_rng(22); stars = np.zeros((H, W), np.float32)
n = 650; stars[rs.integers(0, 1400, n), rs.integers(0, W, n)] = rs.uniform(0.35, 1, n)
stars = blur(stars, 0.8) * 3.0
snowmask = (sw * mtn[..., None]).astype(np.float32)
glow = np.zeros((H, W), np.float32)
for cx, cy in huts:
    glow += np.exp(-(((xx - cx) ** 2 + (yy - cy) ** 2) / (2 * 26.0 ** 2)))
glow = glow[..., None]
windows = np.zeros((H, W), np.float32)
for cx, cy in huts:
    windows[int(cy) - 4:int(cy) + 5, cx - 8:cx + 2] = 1
windows = blur(windows, 1.0)[..., None]

def render(st):
    tt = np.clip(yy / 1700, 0, 1)[..., None] ** 1.1
    sky = lerp(np.array(st['top']), np.array(st['bot']), tt) + clouds[..., None] * np.array(st.get('cloud', [0.9, 0.9, 0.9])) * st.get('cl', 0.6)
    if st.get('stars'): sky = sky + stars[..., None] * st['stars']
    day = fg * np.array(st['mul']) + np.array(st.get('add', [0, 0, 0]))
    nightfg = fg * np.array([0.10, 0.13, 0.22]) + snowmask * np.array([0.10, 0.13, 0.22])
    f = lerp(day, nightfg, st['night'])
    lights = st.get('lights', 0)
    f = f + (glow * np.array([1.0, 0.62, 0.25]) * 0.55 + windows * np.array([1.0, 0.8, 0.45])) * lights
    out = f * (1 - A[..., None]) + sky * A[..., None]
    return np.clip(out, 0, 1), np.clip(f, 0, 1)

K = {
    'night':   dict(top=[.008, .015, .045], bot=[.03, .055, .12], stars=1.0, cl=.05, cloud=[.2, .2, .3], mul=[1, 1, 1], night=1, lights=1),
    'fajr':    dict(top=[.06, .09, .24], bot=[.70, .50, .46], stars=.25, cl=.3, cloud=[.8, .55, .55], mul=[.46, .48, .64], night=.5, lights=.6),
    'sunrise': dict(top=[.32, .52, .80], bot=[1.0, .78, .55], cl=.6, cloud=[1, .85, .7], mul=[1.05, .9, .76], add=[.02, .01, 0], night=0),
    'day':     dict(top=[.13, .38, .82], bot=[.62, .80, .97], cl=.75, cloud=[1, 1, 1], mul=[1, 1, 1], night=0),
    'asr':     dict(top=[.16, .38, .72], bot=[.80, .84, .82], cl=.7, cloud=[1, .98, .92], mul=[1.05, .98, .88], night=0),
    'golden':  dict(top=[.24, .35, .60], bot=[1.0, .72, .44], cl=.6, cloud=[1, .8, .6], mul=[1.1, .86, .62], add=[.02, 0, 0], night=0),
    'maghrib': dict(top=[.17, .13, .36], bot=[.96, .46, .30], cl=.5, cloud=[.95, .5, .45], mul=[.74, .55, .52], night=.35, lights=.5),
    'isha':    dict(top=[.020, .045, .110], bot=[.05, .11, .21], stars=.6, cl=.08, cloud=[.25, .25, .35], mul=[1, 1, 1], night=1, lights=1),
}

def shade(side):
    # side=+1: light from the left, so faces turned right fall into shade.
    s = np.clip(-gx * side * 2.2, 0, 1) * mtn * 0.7
    s = blur(s, 2.0)
    s = np.maximum(s, (f1 | f2).astype(np.float32) * 0.12)
    s = s * (1 - A)
    return np.dstack([np.full((H, W), 18, np.uint8), np.full((H, W), 24, np.uint8),
                      np.full((H, W), 52, np.uint8), (np.clip(s, 0, 1) * 255).astype(np.uint8)])

if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    for name, st in K.items():
        out, f = render(st)
        Image.fromarray((out * 255).astype(np.uint8)).save(OUT + f'{name}.jpg', quality=88)
        rgba = np.dstack([(f * 255).astype(np.uint8), ((1 - A) * 255).astype(np.uint8)])
        Image.fromarray(rgba, 'RGBA').save(OUT + f'{name}-front.webp', quality=82)
    Image.fromarray(shade(1), 'RGBA').save(OUT + 'shadeL.webp', quality=85)
    Image.fromarray(shade(-1), 'RGBA').save(OUT + 'shadeR.webp', quality=85)
    print('horizon y (design):', float(np.median(mline)) / H * 844, 'forest top', 1560 / H * 844)
