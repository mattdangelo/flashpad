"""Builds the README demo gifs: a recording of the app composited into a phone outline on a dark background whose
glow follows the flashlight's brightness.

    python demo.py fit             # fit the phone outline and glow from the current repo/demo.gif
    python demo.py record demo     # record the pad drag and SOS on the connected device
    python demo.py record presets  # record making and playing a preset
    python demo.py build           # compose both recordings, one after the other, into repo/demo.gif

Work files go in --work (default: a flashpad-demo folder in the system temp folder). See ../SKILL.md.
"""
import argparse, functools, glob, os, shutil, subprocess, sys, tempfile, time
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.abspath(os.path.join(HERE, '..', '..', '..', '..'))

# Gif layout: 400x720 at 25 fps, the screen is a rounded rect fitted to the phone outline
GW, GH, FPS = 400, 720, 25
DT = 1 / FPS
L, T, R, B, RAD = 59.25, 46.0, 340.5, 674.0, 30

# Device layout, in px of a 1008x2244 screen (Pixel 9 Pro XL at display size 1008x2244, density 306).
# Re-measure with `python demo.py layout` if the device or the app's layout changes.
DW, DH = 1008, 2244
PAD_TOP, PAD_BOT = 149, 2202          # the pad spans rows [PAD_TOP, PAD_BOT)
PAD_X = 504.0                         # pad centre column, also the sun's centre
SUN_Y = (PAD_TOP + PAD_BOT) / 2       # the sun sits in the middle of the pad, at brightness 0.5
SOS_XY = (130.0, 221.0)
RECORD_XY = (892.5, 221.0)
PRESET1_XY = (222.0, 221.0)
PROBE = (200, 1700)                   # a pad pixel nothing is drawn over, to read the brightness
PAD_OFF, PAD_ON = 0x44, 0xCC          # pad colour at brightness 0 and 1 (DarkGray to LightGray)

SX, SY = (R - L) / DW, (B - T) / DH
X0, Y0, X1, Y1 = 58, 45, 342, 676     # gif rect the scaled recording is pasted into
STATUS_ROWS = int(np.floor(T + PAD_TOP * SY))  # gif rows above the pad: a clean 12:00 status bar, kept as is
ADB = os.environ.get('ADB') or shutil.which('adb') or r'F:\Android\SDK\platform-tools\adb.exe'


def adb(*args, **kw):
    return subprocess.run([ADB, *args], check=True, **kw)


def brightness_of_gray(v):
    return (float(v) - PAD_OFF) / (PAD_ON - PAD_OFF)


def halo(b):
    # The halo comes on with the flashlight; ramped over the dimmest levels so fades don't pop
    return min(1.0, b / 0.06) if b > 0 else 0.0


# ---- fit -------------------------------------------------------------------------------------------------------------

def fit(work):
    """Per-pixel model of the background, outline and glow as a function of the pad brightness b:
    pixel = c0 + c1*b + c2*halo(b) + c3*b^2, fitted by least squares to every frame of repo/demo.gif"""
    im = Image.open(os.path.join(REPO, 'repo', 'demo.gif'))
    frames = []
    for i in range(im.n_frames):
        im.seek(i)
        frames.append(np.asarray(im.convert('RGB'), dtype=np.float32))
    F = np.stack(frames)
    # A pad pixel, in gif coordinates, that the touch dot never covers
    b = np.clip([brightness_of_gray(f[500, 120, 0]) for f in F], 0, 1)
    X = np.stack([np.ones_like(b), b, [halo(x) for x in b], b * b], 1).astype(np.float32)
    coef, *_ = np.linalg.lstsq(X, F.reshape(len(F), -1), rcond=None)
    err = np.abs(X @ coef - F.reshape(len(F), -1)).reshape(F.shape)
    outside = np.ones((GH, GW), bool); outside[40:680, 52:348] = False
    print(f'fit: {len(F)} frames, error outside the screen mean {err[:, outside].mean():.2f}, max {err[:, outside].max():.1f}')
    np.savez_compressed(os.path.join(work, 'model.npz'), coef=coef.reshape(4, GH, GW, 3), first=F[0])


@functools.lru_cache(maxsize=1)
def model_data(work):
    path = os.path.join(work, 'model.npz')
    if not os.path.exists(path):
        sys.exit('Run `python demo.py fit` first')
    z = np.load(path)
    return z['coef'], z['first']


yy, xx = np.mgrid[0:GH, 0:GW] + 0.5
_cx = np.clip(xx, L + RAD, R - RAD); _cy = np.clip(yy, T + RAD, B - RAD)
ALPHA = np.clip(RAD - np.hypot(xx - _cx, yy - _cy) + 0.5, 0, 1)[..., None]
INNER = ALPHA[..., 0] >= 1


# ---- record ----------------------------------------------------------------------------------------------------------

def y_for(b):
    return int(round(PAD_BOT - b * (PAD_BOT - PAD_TOP)))


DEMO_Y_START, DEMO_Y_TOP = y_for(0.06), y_for(0.96)
PRESET_TAPS = [(y_for(0.9), 0.2), (y_for(0.4), 0.2), (y_for(0.7), 0.7)]  # (row, seconds held)


def demo_script():
    x = int(PAD_X); s = [f'sleep 2', f'input motionevent DOWN {x} {DEMO_Y_START}', 'sleep 1', f'y={DEMO_Y_START}',
                         # A slow drag in 6 px steps, so every pad colour gets captured; it's retimed afterwards
                         f'while [ $y -gt {DEMO_Y_TOP} ]; do y=$((y-6)); [ $y -lt {DEMO_Y_TOP} ] && y={DEMO_Y_TOP}; input motionevent MOVE {x} $y; done',
                         'sleep 1',
                         f'while [ $y -lt {int(SUN_Y)} ]; do y=$((y+6)); [ $y -gt {int(SUN_Y)} ] && y={int(SUN_Y)}; input motionevent MOVE {x} $y; done',
                         'sleep 1', f'input motionevent UP {x} {int(SUN_Y)}', 'sleep 2',
                         # SOS, stopped in the 1.4 s gap at the end of its 6.8 s pattern
                         f'input tap {int(SOS_XY[0])} {int(SOS_XY[1])}', 'sleep 6.0', f'input tap {int(SOS_XY[0])} {int(SOS_XY[1])}', 'sleep 2']
    return s


def presets_script():
    x = int(PAD_X); rx, ry = map(int, RECORD_XY); px, py = map(int, PRESET1_XY)
    s = ['sleep 2', f'input tap {rx} {ry}', 'sleep 0.8']
    for k, (y, hold) in enumerate(PRESET_TAPS):
        s.append(f'input motionevent DOWN {x} {y}; sleep {hold}; input motionevent UP {x} {y}')
        s.append('sleep 0.3' if k < len(PRESET_TAPS) - 1 else 'sleep 0.7')
    s += [f'input tap {rx} {ry}', 'sleep 1.2', f'input tap {px} {py}', 'sleep 10', f'input tap {px} {py}', 'sleep 1.2',
          # Delete it, so the gif ends as it starts, with only SOS in the hotbar: press and hold, then tap the cross
          f'input motionevent DOWN {px} {py}; sleep 1.0; input motionevent UP {px} {py}', 'sleep 0.6',
          f'input tap {px} {py}', 'sleep 2']
    return s


def demo_mode(on):
    def sysui(*a):
        adb('shell', 'am', 'broadcast', '-a', 'com.android.systemui.demo', '-e', 'command', *a, stdout=subprocess.DEVNULL)
    if not on:
        sysui('exit'); return
    adb('shell', 'settings', 'put', 'global', 'sysui_demo_allowed', '1')
    sysui('enter'); sysui('clock', '-e', 'hhmm', '1200'); sysui('notifications', '-e', 'visible', 'false')


def record(work, name):
    if name == 'presets':
        out = adb('exec-out', 'screencap', '-p', capture_output=True).stdout
        tmp = os.path.join(work, 'check.png'); open(tmp, 'wb').write(out)
        a = np.asarray(Image.open(tmp).convert('L'))
        if a[190:250, 180:840].max() > PAD_OFF + 8:
            sys.exit('The device has presets saved: delete them first, so the new one is "1"')
    lines = demo_script() if name == 'demo' else presets_script()
    sh = os.path.join(work, f'{name}.sh')
    with open(sh, 'w', newline='\n') as f:
        f.write('\n'.join(lines) + '\n')
    demo_mode(True)
    try:
        adb('push', sh, f'/data/local/tmp/{name}.sh', stdout=subprocess.DEVNULL)
        adb('shell', f'screenrecord --bit-rate 40000000 --time-limit 170 /sdcard/{name}.mp4 & sleep 1; '
                     f'sh /data/local/tmp/{name}.sh; sleep 1; kill -INT %1; wait')
        time.sleep(2)
        mp4 = os.path.join(work, f'{name}.mp4')
        adb('pull', f'/sdcard/{name}.mp4', mp4, stdout=subprocess.DEVNULL)
        adb('shell', f'rm /sdcard/{name}.mp4 /data/local/tmp/{name}.sh')
    finally:
        demo_mode(False)
    extract(work, name)
    if name == 'presets':
        print('The recording ends by deleting its preset: check the hotbar on the device shows only SOS')


def extract(work, name):
    d = os.path.join(work, name)
    shutil.rmtree(d, ignore_errors=True); os.makedirs(d)
    mp4 = os.path.join(work, f'{name}.mp4')
    # screenrecord only writes a frame when the screen changes: keep every frame and its time
    subprocess.run(['ffmpeg', '-v', 'quiet', '-i', mp4, '-fps_mode', 'passthrough', os.path.join(d, '%04d.png')], check=True)
    pts = subprocess.run(['ffprobe', '-v', 'error', '-select_streams', 'v:0', '-show_entries', 'frame=pts_time',
                          '-of', 'csv=p=0', mp4], check=True, capture_output=True, text=True).stdout.split()
    open(os.path.join(d, 'pts.txt'), 'w').write('\n'.join(pts))
    print(f'{name}: {len(pts)} frames over {float(pts[-1]):.1f} s')


# ---- compose ---------------------------------------------------------------------------------------------------------

class Capture:
    def __init__(self, work, name):
        d = os.path.join(work, name)
        self.files = sorted(glob.glob(os.path.join(d, '*.png')))
        self.pts = np.array([float(x) for x in open(os.path.join(d, 'pts.txt')).read().split()])
        rows = []
        for f in self.files:
            a = np.asarray(Image.open(f).convert('RGB')).astype(int)
            rx, ry = map(int, RECORD_XY)
            rows.append((brightness_of_gray(a[PROBE[1], PROBE[0], 0]),
                         a[ry, rx, 0] - a[ry, rx, 1] > 40,       # record button red: recording
                         a[205:240, 95:165, 0].max() > 250,      # SOS label white: SOS playing
                         a[195:250, 180:840, 0].max() >= 250,    # a preset label white: preset playing
                         a[195:250, 180:300, 0].max() >= 150,    # preset 1's label, or its cross, is showing
                         ((a[195:250, 180:300, 0] > 200) & (a[195:250, 180:300, 1] < 120)).any()))  # the red cross
        self.b = np.array([r[0] for r in rows])
        self.recording = np.array([r[1] for r in rows])
        self.sos = np.array([r[2] for r in rows])
        self.playing = np.array([r[3] for r in rows])
        self.has_preset = np.array([r[4] for r in rows])
        self.cross = np.array([r[5] for r in rows])

    def at(self, t):
        """The frame on screen at time t"""
        return int(np.clip(np.searchsorted(self.pts, t, side='right') - 1, 0, len(self.pts) - 1))


def first(mask, after=0):
    return after + int(np.argmax(mask[after:]))


@functools.lru_cache(maxsize=4096)
def scaled(path):
    im = Image.open(path).convert('RGB')
    pad = 8
    big = Image.new('RGB', (DW + 2 * pad, DH + 2 * pad), (17, 17, 17))
    big.paste(im, (pad, pad))
    box = ((X0 - L) / SX + pad, (Y0 - T) / SY + pad, (X1 - L) / SX + pad, (Y1 - T) / SY + pad)
    return np.asarray(big.resize((X1 - X0, Y1 - Y0), Image.LANCZOS, box=box), dtype=np.float32)


def draw_dot(img, x, y):
    # The touch indicator: a light dot with a grey ring and a faint light rim, antialiased by supersampling
    gx, gy = L + x * SX, T + y * SY
    ss, n = 4, 24
    x0, y0 = int(gx - n / 2), int(gy - n / 2)
    sub = np.mgrid[0:n * ss, 0:n * ss]
    d = np.hypot(x0 + (sub[1] + 0.5) / ss - gx, y0 + (sub[0] + 0.5) / ss - gy)
    reg = img[y0:y0 + n, x0:x0 + n]
    for mask, col, a in (((d >= 8.7) & (d < 9.8), 255, 0.18), ((d >= 7.2) & (d < 8.7), 150, 1.0), (d < 7.2, 234, 1.0)):
        k = mask.reshape(n, ss, n, ss).mean(axis=(1, 3))[..., None] * a
        reg[:] = reg * (1 - k) + col * k


def render(work, path, b, dot=None):
    coef, first_frame = model_data(work)
    b = float(np.clip(b, 0, 1))
    bg = coef[0] + coef[1] * b + coef[2] * halo(b) + coef[3] * b * b
    c = np.full((GH, GW, 3), 17.0, np.float32)
    c[Y0:Y1, X0:X1] = scaled(path)
    c[:STATUS_ROWS] = first_frame[:STATUS_ROWS]
    out = np.where(INNER[..., None], c, bg + ALPHA * (c - 18.0))
    if dot is not None:
        draw_dot(out, *dot)
    return np.clip(out + 0.5, 0, 255).astype(np.uint8)


def encode(work, frames, name='demo'):
    d = os.path.join(work, f'{name}-out')
    shutil.rmtree(d, ignore_errors=True); os.makedirs(d)
    for i, f in enumerate(frames):
        Image.fromarray(f).save(os.path.join(d, f'{i:04d}.png'))
    out = os.path.join(REPO, 'repo', f'{name}.gif')
    # One palette for the whole gif, no dithering: the frames are almost all grey, so the palette holds them exactly
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-framerate', str(FPS), '-i', os.path.join(d, '%04d.png'), '-vf',
                    'split[a][b];[a]palettegen=stats_mode=full[p];[b][p]paletteuse=dither=none:diff_mode=rectangle',
                    '-loop', '0', out], check=True)
    print(f'{out}: {len(frames)} frames, {os.path.getsize(out) / 1e6:.2f} MB')


def ease(u):
    return 4 * u ** 3 if u < 0.5 else 1 - (-2 * u + 2) ** 3 / 2


def tap_dots(dots, frame_index, xy):
    # A tap shows the dot for the 4 frames up to the one where the tap takes effect
    for j in range(frame_index - 3, frame_index + 1):
        dots[j] = xy


def build_demo(work):
    cap = Capture(work, 'demo')
    i_down = first(cap.b > 0.03)
    i_sos_on = first(cap.sos)
    i_top = int(np.argmax(cap.b[:i_sos_on]))
    i_release = first(cap.b < 0, i_top)
    i_sos_off = first(~cap.sos, i_sos_on)

    def nearest(lo, hi, b):
        return lo + int(np.argmin(np.abs(cap.b[lo:hi] - b)))

    # (first frame, end frame, start row, end row): hold where they're equal, else an eased drag
    drag = [(20, 36, DEMO_Y_START, DEMO_Y_START), (36, 88, DEMO_Y_START, DEMO_Y_TOP), (88, 120, DEMO_Y_TOP, DEMO_Y_TOP),
            (120, 152, DEMO_Y_TOP, SUN_Y), (152, 164, SUN_Y, SUN_Y)]
    F_SOS = 189
    n_sos = int(round((cap.pts[i_sos_off] - cap.pts[i_sos_on]) / DT))
    TOTAL = F_SOS + n_sos + 25  # 1 s after SOS stops, then the presets recording starts
    frames, dots = [], {}
    tap_dots(dots, F_SOS, SOS_XY); tap_dots(dots, F_SOS + n_sos, SOS_XY)
    for i in range(TOTAL):
        idx, dot = 0, dots.get(i)
        for s0, s1, ya, yb in drag:
            if s0 <= i < s1:
                y = ya + (yb - ya) * ease((i - s0) / (s1 - s0))
                b = (PAD_BOT - y) / (PAD_BOT - PAD_TOP)
                # Retime the slow drag: show the capture whose brightness is closest to the eased curve
                idx = nearest(i_down, i_top + 1, b) if s1 <= 120 else nearest(i_top, i_release, b)
                dot = (PAD_X, y)
        if F_SOS <= i < F_SOS + n_sos:
            idx = cap.at(cap.pts[i_sos_on] + (i - F_SOS) * DT)
        frames.append(render(work, cap.files[idx], cap.b[idx], dot))
    return frames


def build_presets(work, loops=2, tail=1.2):
    cap = Capture(work, 'presets')
    i_rec_on = first(cap.recording); i_rec_off = first(~cap.recording, i_rec_on)
    i_play_on = first(cap.playing, i_rec_off); i_play_off = first(~cap.playing, i_play_on)
    lit = cap.b > 0.02
    press_starts = [i for i in range(i_play_on, i_play_off) if lit[i] and not lit[i - 1]]
    loop_starts = cap.pts[press_starts][::len(PRESET_TAPS)]
    # Cut from the pause before loop `loops + 1` to just after the real stop tap: every loop looks the same
    t_start = cap.pts[i_rec_on] - 0.8
    t_cut = loop_starts[loops] - 0.35
    t_after = cap.pts[i_play_off] + 0.02
    n_main = int(round((t_cut - t_start) / DT))
    # End `tail` seconds after the preset is deleted (screenrecord writes no frames once the screen stops changing)
    i_gone = first(~cap.has_preset, first(cap.cross, i_play_off))
    n_tail = int(round((cap.pts[i_gone] - t_after + tail) / DT))
    idxs = [cap.at(t_start + k * DT) for k in range(n_main)] + [cap.at(t_after + k * DT) for k in range(n_tail)]

    dots = {}
    for event, xy in ((i_rec_on, RECORD_XY), (i_rec_off, RECORD_XY), (i_play_on, PRESET1_XY)):
        tap_dots(dots, next(k for k, c in enumerate(idxs) if c >= event), xy)
    tap_dots(dots, n_main, PRESET1_XY)
    # Deleting: the cross shows partway through the press and hold, then a tap on the cross removes the preset
    i_cross = first(cap.cross, i_play_off)
    k_cross = next(k for k, c in enumerate(idxs) if c >= i_cross)
    for j in range(k_cross - int(round(0.45 / DT)), k_cross + int(round(0.5 / DT))):
        dots[j] = PRESET1_XY
    tap_dots(dots, next(k for k, c in enumerate(idxs) if c >= i_gone), PRESET1_XY)
    tap_rows = np.array([y for y, _ in PRESET_TAPS])
    frames = []
    for k, idx in enumerate(idxs):
        dot = dots.get(k)
        if dot is None and i_rec_on <= idx < i_rec_off and lit[idx]:
            # A press on the pad while recording: the dot sits where that press was made
            y = PAD_BOT - cap.b[idx] * (PAD_BOT - PAD_TOP)
            dot = (PAD_X, float(tap_rows[np.argmin(np.abs(tap_rows - y))]))
        frames.append(render(work, cap.files[idx], cap.b[idx], dot))
    return frames


def layout():
    out = adb('exec-out', 'screencap', '-p', capture_output=True).stdout
    tmp = os.path.join(tempfile.gettempdir(), 'flashpad-layout.png'); open(tmp, 'wb').write(out)
    a = np.asarray(Image.open(tmp).convert('L')).astype(int)
    rows = np.where(a[:, a.shape[1] // 2] == PAD_OFF)[0]; cols = np.where(a[1600] == PAD_OFF)[0]
    print('screen', a.shape[::-1], 'pad rows', rows[0], rows[-1] + 1, 'pad cols', cols[0], cols[-1] + 1)
    print('Compare with DW, DH, PAD_TOP, PAD_BOT and PAD_X at the top of demo.py')


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument('command', choices=['fit', 'record', 'build', 'extract', 'layout'])
    p.add_argument('gif', nargs='?', choices=['demo', 'presets'])
    p.add_argument('--work', default=os.path.join(tempfile.gettempdir(), 'flashpad-demo'))
    a = p.parse_args()
    os.makedirs(a.work, exist_ok=True)
    if a.command in ('record', 'extract') and not a.gif:
        p.error('say which gif: demo or presets')
    if a.command == 'fit':
        fit(a.work)
    elif a.command == 'layout':
        layout()
    elif a.command == 'record':
        record(a.work, a.gif)
    elif a.command == 'extract':
        extract(a.work, a.gif)
    else:
        encode(a.work, build_demo(a.work) + build_presets(a.work))


if __name__ == '__main__':
    main()
