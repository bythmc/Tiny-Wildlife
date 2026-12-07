"""Sintetiza el zumbido de la mosca (bucle sin costura) y su capa de cercania, y regenera el despegue.

Uso: python3 -I sintetizar.py   (necesita numpy y ffmpeg con libvorbis). Escribe en src/main/resources/assets/tinywildlife/sounds/fly.
Nada de esta carpeta entra al jar.

Por que suena menos robotico que las muestras de antes:
  - Bucle continuo (el juego lo repite sin cortes) en vez de una muestra de 0.6 s disparada cada 0.5 s.
  - Aleteo de ~190 Hz con modulacion de frecuencia lenta y irregular (varias componentes), no un tono fijo.
  - Dos alas ligeramente desafinadas (batido lento de ~2 Hz) y armonicos con amplitud y fase que derivan solos (no multiplos exactos).
  - Ruido de aire filtrado y modulado al ritmo del aleteo, y una resonancia del torax (~550 Hz).
  - Todo es periodico en la duracion del bucle (frecuencias multiplos de 1/L), asi que no hay salto al repetir.
"""
import os
import subprocess
import tempfile
import wave

import numpy as np

SR = 44100
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.abspath(os.path.join(HERE, "..", "..", "src", "main", "resources", "assets", "tinywildlife", "sounds", "fly"))


def q(f, length):
    """Frecuencia con un numero entero de ciclos en el bucle."""
    return max(1.0, round(f * length)) / length


def curve_apply(x, curve):
    spectrum = np.fft.rfft(x)
    freqs = np.fft.rfftfreq(len(x), 1.0 / SR)
    return np.fft.irfft(spectrum * curve(freqs), n=len(x))


def smooth_lp(f, fc, order=2):
    return 1.0 / np.sqrt(1.0 + (f / fc) ** (2 * order))


def smooth_hp(f, fc, order=2):
    return 1.0 - smooth_lp(f, fc, order) + 1e-9 if False else (f / fc) ** order / np.sqrt(1.0 + (f / fc) ** (2 * order))


def wing_layer(t, length, f0, harmonics, rolloff, rng, wander):
    """Un ala: aleteo con FM lenta periodica y armonicos que derivan en amplitud y fase."""
    fm = [(0.5, 0.020), (1.5, 0.014), (3.0, 0.009), (6.5, 0.006)]
    theta = 2 * np.pi * q(f0, length) * t
    for freq, dev in fm:
        f = q(freq * rng.uniform(0.85, 1.15), length)
        theta += -2 * np.pi * q(f0, length) * dev / f * np.cos(2 * np.pi * f * t + rng.uniform(0, 2 * np.pi))
    out = np.zeros_like(t)
    for k in range(1, harmonics + 1):
        amp = k ** (-rolloff) * rng.uniform(0.6, 1.4)
        am = 1.0 + 0.30 * np.sin(2 * np.pi * q(rng.uniform(0.5, 4.0), length) * t + rng.uniform(0, 2 * np.pi))
        drift = wander * np.sin(2 * np.pi * q(rng.uniform(0.5, 2.5), length) * t + rng.uniform(0, 2 * np.pi))
        out += amp * am * np.sin(k * theta + rng.uniform(0, 2 * np.pi) + drift)
    return out


def buzz(length, f0, harmonics, rolloff, noise_gain, noise_band, formant, lowpass, seed):
    rng = np.random.default_rng(seed)
    n = int(round(SR * length))
    t = np.arange(n) / SR
    left = wing_layer(t, length, f0, harmonics, rolloff, rng, 0.35)
    # La otra ala, un poco mas aguda: batido lento (frecuencia multiplo de 1/L).
    right = wing_layer(t, length, f0 + q(2.0, length), harmonics, rolloff, rng, 0.35)
    tone = left + 0.55 * right
    # Ruido de aire, modulado con el aleteo.
    noise = rng.standard_normal(n)
    noise = curve_apply(noise, lambda f: smooth_hp(f, noise_band[0]) * smooth_lp(f, noise_band[1]))
    flap = 0.6 + 0.4 * np.cos(2 * np.pi * q(f0, length) * t + rng.uniform(0, 2 * np.pi))
    noise = noise / max(noise.std(), 1e-9) * tone.std() * noise_gain * flap
    x = tone + noise
    # Variacion lenta de amplitud (periodica).
    slow = np.ones(n)
    for freq, amp in ((0.5, 0.16), (1.5, 0.10), (3.5, 0.06)):
        slow += amp * np.sin(2 * np.pi * q(freq, length) * t + rng.uniform(0, 2 * np.pi))
    x = x * slow
    # Resonancia del torax y filtros de corte.
    x = curve_apply(x, lambda f: smooth_hp(f, 90.0) * (1.0 + formant * np.exp(-((f - 550.0) / 380.0) ** 2)) * smooth_lp(f, lowpass))
    return x / np.abs(x).max() * 0.6


def takeoff(seed, f_start, f_end, duration=0.5):
    rng = np.random.default_rng(seed)
    n = int(SR * duration)
    t = np.arange(n) / SR
    s = np.clip(t / (duration * 0.8), 0.0, 1.0)
    freq = f_start + (f_end - f_start) * s * s * (3 - 2 * s)
    freq = freq * (1 + 0.03 * np.sin(2 * np.pi * 7.0 * t + rng.uniform(0, 6.28)) + 0.015 * np.sin(2 * np.pi * 13.0 * t))
    theta = 2 * np.pi * np.cumsum(freq) / SR
    tone = np.zeros(n)
    for k in range(1, 11):
        tone += k ** -1.1 * rng.uniform(0.7, 1.3) * np.sin(k * theta + rng.uniform(0, 6.28))
    tone += 0.5 * sum(k ** -1.1 * np.sin(k * theta * 1.011 + rng.uniform(0, 6.28)) for k in range(1, 7))
    noise = curve_apply(rng.standard_normal(n), lambda f: smooth_hp(f, 700.0) * smooth_lp(f, 6000.0))
    noise = noise / noise.std() * tone.std() * 0.55
    env_tone = np.clip(t / 0.03, 0, 1) * np.exp(-np.clip(t - 0.12, 0, None) * 3.0)
    env_noise = np.clip(t / 0.01, 0, 1) * np.exp(-t * 9.0)
    x = tone * env_tone + noise * env_noise
    x = curve_apply(x, lambda f: smooth_hp(f, 90.0) * (1.0 + 0.8 * np.exp(-((f - 550.0) / 380.0) ** 2)) * smooth_lp(f, 5000.0))
    x *= np.clip((duration - t) / 0.05, 0, 1)
    return x / np.abs(x).max() * 0.8


def write_ogg(x, name):
    pcm = (np.clip(x, -1, 1) * 32767).astype(np.int16)
    with tempfile.TemporaryDirectory() as tmp:
        wav = os.path.join(tmp, "a.wav")
        with wave.open(wav, "wb") as handle:
            handle.setnchannels(1)
            handle.setsampwidth(2)
            handle.setframerate(SR)
            handle.writeframes(pcm.tobytes())
        os.makedirs(OUT, exist_ok=True)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", wav, "-c:a", "libvorbis", "-q:a", "5", "-ac", "1",
                        os.path.join(OUT, name + ".ogg")], check=True)


def main():
    loop = buzz(2.0, 190.0, 14, 1.1, 0.30, (700.0, 5000.0), 1.2, 3500.0, 11)
    near = buzz(1.6, 172.0, 26, 0.75, 0.60, (1200.0, 9000.0), 0.4, 9000.0, 23)
    write_ogg(loop, "buzz_loop")
    write_ogg(near, "buzz_near")
    write_ogg(takeoff(5, 140.0, 255.0), "takeoff1")
    write_ogg(takeoff(9, 155.0, 285.0, 0.45), "takeoff2")
    for name, x in (("buzz_loop", loop), ("buzz_near", near)):
        print(name, "salto en la costura", round(float(abs(x[0] - x[-1])), 4), "pico", round(float(abs(x).max()), 2))


if __name__ == "__main__":
    main()
