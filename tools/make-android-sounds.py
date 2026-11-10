"""Synthesizes the app's short sound effects (original, no samples) into android-quiz/app/src/main/res/raw.
Usage: python tools/make-android-sounds.py"""
import math, os, struct, wave

RATE = 44100
OUT = os.path.join(os.path.dirname(__file__), '..', 'android-quiz', 'app', 'src', 'main', 'res', 'raw')


def tone(freq, dur, vol=0.5, attack=0.005, decay=None, shape='sine', bend=0.0):
    n = int(RATE * dur)
    decay = decay if decay is not None else dur
    out = []
    phase = 0.0
    for i in range(n):
        t = i / RATE
        f = freq * (1 + bend * t / dur)
        phase += 2 * math.pi * f / RATE
        if shape == 'sine':
            s = math.sin(phase) + 0.25 * math.sin(2 * phase) + 0.08 * math.sin(3 * phase)
        else:  # soft square
            s = math.tanh(3 * math.sin(phase)) * 0.6
        env = min(1.0, t / attack) * math.exp(-4.0 * t / decay)
        out.append(s * env * vol)
    return out


def mix(*parts):
    n = max(len(p) + off for off, p in parts)
    buf = [0.0] * n
    for off, p in parts:
        for i, v in enumerate(p):
            buf[off + i] += v
    return buf


def at(sec):
    return int(RATE * sec)


def save(name, buf):
    peak = max(1e-9, max(abs(v) for v in buf))
    scale = 0.8 / peak if peak > 0.8 else 1.0
    with wave.open(os.path.join(OUT, name + '.wav'), 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE)
        w.writeframes(b''.join(struct.pack('<h', int(max(-1, min(1, v * scale)) * 32767)) for v in buf))


os.makedirs(OUT, exist_ok=True)
# correct: two rising notes (E6, A6)
save('sfx_correct', mix((0, tone(1318.5, 0.12, 0.45)), (at(0.09), tone(1760.0, 0.28, 0.5))))
# wrong: two low falling notes, soft
save('sfx_wrong', mix((0, tone(311.1, 0.14, 0.45, shape='square')), (at(0.11), tone(233.1, 0.26, 0.45, shape='square', bend=-0.08))))
# tap: very short click
save('sfx_tap', tone(1046.5, 0.035, 0.35, attack=0.001, decay=0.02))
# complete: arpeggio C E G C
save('sfx_complete', mix(*[(at(0.11 * k), tone(f, 0.45 - 0.05 * k, 0.4)) for k, f in enumerate([1046.5, 1318.5, 1568.0, 2093.0])]))
# streak: bright sparkle
save('sfx_streak', mix(*[(at(0.06 * k), tone(f, 0.3, 0.3)) for k, f in enumerate([1568.0, 1975.5, 2349.3, 2637.0, 3136.0])]))
print('ok')
