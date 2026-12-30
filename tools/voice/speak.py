#!/usr/bin/env python3
"""Speaks a share of the pieces with Qwen3-TTS (Apache-2.0) in the voice of reference-<language>.mp3.

    python tools/voice/speak.py <language> <share> <shares> <output folder>

The reference was designed from a description, it is nobody's voice: a woman in her mid thirties,
neutral and calm, medium pitch, even pace, factual like a navigation voice. Every piece is read
back by a speech recogniser and spoken again until the two agree.
"""
import json
import os
import re
import sys

import librosa
import numpy as np
import soundfile as sf
import torch
from faster_whisper import WhisperModel
from num2words import num2words
from qwen_tts import Qwen3TTSModel

from lines import LANGUAGE, POINT, SAMPLE, pieces

HERE = os.path.dirname(os.path.abspath(__file__))
TRIES = 6


def plain(text, language):
    """Only what counts for a comparison: numbers as words, no punctuation, no case."""
    text = re.sub(r"(\d)[.,](\d)", lambda m: f"{m[1]} {POINT[language]} {m[2]}", text)
    text = text.replace("%", {"de": " prozent", "en": " percent"}[language])
    text = re.sub(r"\d+", lambda m: f" {num2words(int(m[0]), lang=language)} ", text).lower()
    text = text.replace("kilometers", "kilometres").replace("kilometer.", "kilometer").replace("ß", "ss").replace("km", "kilometer")
    return re.sub(r"[^a-zäöü]", "", text.replace("and", "") if language == "en" else text)


def cut(wave, rate):
    """Without the silence around it, at one loudness, with soft ends."""
    wave = np.asarray(wave, dtype=np.float32)
    voiced, _ = librosa.effects.trim(wave, top_db=38, frame_length=512, hop_length=128)
    loud = voiced[np.abs(voiced) > 0.02]
    if len(voiced) < rate * 0.12 or not len(loud):
        return None
    voiced = voiced * (0.13 / np.sqrt(np.mean(loud ** 2)))
    peak = np.abs(voiced).max()
    if peak > 0.93:
        voiced = voiced * (0.93 / peak)
    edge = int(rate * 0.006)
    voiced[:edge] *= np.linspace(0, 1, edge)
    voiced[-edge * 3:] *= np.linspace(1, 0, edge * 3)
    return np.concatenate([np.zeros(int(rate * 0.01), np.float32), voiced, np.zeros(int(rate * 0.03), np.float32)])


def main(language, share, shares, out):
    os.makedirs(out, exist_ok=True)
    ear = WhisperModel("medium", device="cpu", compute_type="int8")
    model = Qwen3TTSModel.from_pretrained("Qwen/Qwen3-TTS-12Hz-1.7B-Base", device_map="cpu", dtype=torch.float32)
    prompt = model.create_voice_clone_prompt(ref_audio=f"{HERE}/reference-{language}.mp3", ref_text=SAMPLE[language])
    report = {}
    for name, text in list(pieces(language).items())[int(share)::int(shares)]:
        best = None
        for attempt in range(TRIES):
            torch.manual_seed(7 + attempt)
            waves, rate = model.generate_voice_clone(
                text=text, language=LANGUAGE[language], voice_clone_prompt=prompt, temperature=0.6 + 0.06 * attempt, max_new_tokens=80,
            )
            wave = cut(waves[0], rate)
            if wave is None:
                continue
            seconds = len(wave) / rate
            heard = " ".join(s.text for s in ear.transcribe(librosa.resample(wave, orig_sr=rate, target_sr=16000), language=language, beam_size=5)[0])
            good = plain(heard, language) == plain(text, language) and seconds < 0.9 + 0.11 * len(text)
            if best is None or good:
                best = (wave, rate, heard.strip(), good, seconds, attempt)
            if good:
                break
        if best is None:
            report[name] = [text, "", False, 0, TRIES]
            continue
        wave, rate, heard, good, seconds, attempt = best
        sf.write(f"{out}/{name}.wav", wave, rate)
        report[name] = [text, heard, good, round(seconds, 2), attempt]
        print(name, report[name], flush=True)
    with open(f"{out}/report-{share}.json", "w", encoding="utf-8") as f:
        json.dump(report, f, ensure_ascii=False, indent=0)


if __name__ == "__main__":
    main(*sys.argv[1:])
