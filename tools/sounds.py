import subprocess, sys, pathlib
import numpy as np

RATE = 48000
OUT = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/res/raw"

VOICES = {
    "bell": ([(1, 1, 2.6), (2, .34, 1.7), (3, .13, 1.0), (4, .05, .6)], .008),
    "box": ([(1, 1, 1.5), (3, .13, .6), (5, .03, .25)], .005),
    "marimba": ([(1, 1, .8), (4, .16, .2), (9, .02, .06)], .005),
    "kalimba": ([(1, 1, 1.25), (2, .1, .6), (5, .04, .15)], .006),
    "harp": ([(1, 1, 1.8), (2, .34, 1.2), (3, .15, .8), (4, .06, .5), (5, .025, .35)], .006),
    "warm": ([(1, 1, 0), (2, .22, 0), (3, .06, 0)], 0),
    "pulse": ([(1, 1, 0), (2, .16, 0)], 0),
    "beep": ([(1, 1, 0), (3, .1, 0)], 0),
}


def hann_rise(n):
    return .5 - .5 * np.cos(np.pi * np.arange(n) / max(1, n))


def note(kind, midi, length):
    partials, attack = VOICES[kind]
    freq = 440 * 2 ** ((midi - 69) / 12)
    if kind in ("warm", "pulse", "beep"):
        n = int(length * RATE)
        rise, fall = {"warm": (.9, 1.8), "pulse": (.02, .16), "beep": (.006, .012)}[kind]
        env = np.ones(n)
        a, r = int(rise * RATE), int(fall * RATE)
        env[:a] = hann_rise(a)
        env[-r:] *= hann_rise(r)[::-1]
        t = np.arange(n) / RATE
        return env * sum(amp * np.sin(2 * np.pi * freq * ratio * t) for ratio, amp, _ in partials)
    longest = max(d for _, _, d in partials)
    n = int((longest * 1.25) * RATE)
    t = np.arange(n) / RATE
    wave = sum(amp * np.exp(-6.9 * t / d) * np.sin(2 * np.pi * freq * ratio * t) for ratio, amp, d in partials if freq * ratio < 9000)
    a, r = int(attack * RATE), int(.25 * RATE)
    wave[:a] *= hann_rise(a)
    wave[-r:] *= hann_rise(r)[::-1]
    return wave


def seq(kind, notes, step, at=0., vel=1., accent=0, pan=.25):
    for i, m in enumerate(notes):
        if m:
            v = vel * (1.12 if accent and i % accent == 0 else 1)
            yield kind, at + i * step, m, v, 0, pan * (((m * 7) % 12) / 5.5 - 1)


def chord(notes, at, length, vel):
    for i, m in enumerate(notes):
        yield "warm", at, m, vel, length, .3 * (i / (len(notes) - 1) * 2 - 1)


def first_light():
    yield from chord([62, 66, 69, 73], 0, 5.4, .3)
    yield from chord([59, 66, 69, 74], 4, 5.4, .3)
    yield from chord([67, 71, 74, 78], 8, 5.4, .27)
    yield from chord([64, 69, 73, 76], 12, 5.6, .3)
    for at, line in ((1, [78, 81, 85]), (5, [81, 78, 74]), (9, [83, 86, 90]), (13, [88, 85, 81])):
        yield from seq("bell", line, .8, at, .5)


def bell():
    for at, line in ((0, [76, 72, 74, 67]), (4, [67, 74, 76, 72])):
        yield from seq("bell", line, .8, at, .9)


def marimba():
    a = [72, 0, 79, 0, 76, 79, 0, 84, 0, 79, 76, 0, 79, 0, 74, 0]
    b = [69, 0, 76, 0, 72, 76, 0, 81, 0, 76, 72, 0, 74, 0, 79, 0]
    yield from seq("marimba", a + b + a + b, .17, 0, .85, 8)
    yield from seq("marimba", [60, 64, 57, 62] * 2, 1.36, 0, .5)


def kalimba():
    for i, line in enumerate(([65, 72, 76, 79, 76, 72], [62, 69, 72, 77, 72, 69], [70, 74, 77, 81, 77, 74], [60, 67, 72, 76, 79, 84])):
        yield from seq("kalimba", line, .3, i * 1.8, .8, 6)


def harp():
    for i, line in enumerate(([60, 64, 67, 72, 76, 79, 84, 88], [57, 64, 69, 72, 76, 81, 84, 88], [65, 69, 72, 77, 81, 84, 89, 93], [67, 71, 74, 79, 83, 86, 91, 95])):
        yield from seq("harp", line, .17, i * 2.4, .62)


def music_box():
    tune = [79, 83, 86, 88, 86, 83, 84, 81, 78, 79, 0, 0, 76, 79, 83, 84, 83, 79, 81, 78, 74, 79, 0, 0]
    yield from seq("box", tune, .36, 0, .85, 3)
    yield from seq("box", [67, 72, 74, 67, 64, 69, 74, 67], 1.08, 0, .42)


def pulse():
    for bar in range(5):
        for at, m, v in ((0, 76, .8), (.28, 76, .8), (.56, 81, .9), (1.12, 83, .75)):
            yield "pulse", bar * 2.2 + at, m, v, .3, 0


def classic():
    for bar in range(10):
        for k in range(4):
            yield "beep", bar * 1.2 + k * .16, 83, .8, .1, 0


SOUNDS = {
    "first_light": (first_light, 18.6), "bell": (bell, 11), "marimba": (marimba, 12.4), "kalimba": (kalimba, 9.4),
    "harp": (harp, 11.6), "music_box": (music_box, 11.2), "pulse": (pulse, 11), "classic": (classic, 12),
}


def render(make, seconds):
    n = int(seconds * RATE)
    mix = np.zeros((n, 2))
    for kind, at, midi, vel, length, pan in make():
        w = note(kind, midi, length) * vel
        i = int(at * RATE)
        w = w[:n - i]
        angle = (pan + 1) * np.pi / 4
        mix[i:i + len(w), 0] += w * np.cos(angle)
        mix[i:i + len(w), 1] += w * np.sin(angle)
    r = int(.3 * RATE)
    mix[-r:] *= hann_rise(r)[::-1, None]
    return mix


def level(x):
    block = int(.4 * RATE)
    power = [np.mean(x[i:i + block] ** 2) for i in range(0, len(x) - block, block // 4)]
    power = np.array(power)
    return np.sqrt(np.mean(power[power > power.max() * .1]))


OUT.mkdir(parents=True, exist_ok=True)
for name, (make, seconds) in SOUNDS.items():
    x = render(make, seconds)
    x *= min(.16 / level(x), .8 / np.abs(x).max())
    noise = (np.random.default_rng(1).random(x.shape) - np.random.default_rng(2).random(x.shape)) / 32768
    pcm = np.where(np.abs(x) > 1e-5, x * 32767 + noise * 32767, 0).round().astype("<i2").tobytes()
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "s16le", "-ar", str(RATE), "-ac", "2", "-i", "-", "-c:a", "libvorbis", "-q:a", "6", str(OUT / f"{name}.ogg")], input=pcm, check=True)
