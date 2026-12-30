"""Reads the sample lines with Chatterbox (MIT), in its own voice and in voices that no person owns."""
import glob
import os
import sys

import torch
import torchaudio
from chatterbox.mtl_tts import ChatterboxMultilingualTTS

from lines import LINES

folder, out = sys.argv[1:]
os.makedirs(out, exist_ok=True)
load = torch.load
torch.load = lambda *a, **k: load(*a, **{"map_location": "cpu", **k})
model = ChatterboxMultilingualTTS.from_pretrained(device="cpu")
for language, text in LINES.items():
    references = {"own": None}
    for path in sorted(glob.glob(f"{folder}/*-{language}.wav") + glob.glob(f"{folder}/kokoro.wav")):
        references[os.path.basename(path).removesuffix(".wav").removesuffix(f"-{language}")] = path
    for name, path in references.items():
        torch.manual_seed(7)
        extra = {"audio_prompt_path": path} if path else {}
        wave = model.generate(text, language_id=language, exaggeration=0.35, cfg_weight=0.5, temperature=0.6, **extra)
        torchaudio.save(f"{out}/chatterbox-{name}-{language}.wav", wave, model.sr)
        print(name, language, wave.shape[-1] / model.sr, flush=True)
