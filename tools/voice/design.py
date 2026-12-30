"""Designs neutral voices from a description with Qwen3-TTS (Apache-2.0) and lets them read the sample lines."""
import os
import sys

import soundfile as sf
import torch
from qwen_tts import Qwen3TTSModel

from lines import LINES

VOICES = {
    "calm": "A woman in her mid thirties, neutral and calm, medium pitch, even pace, clear studio sound, speaks standard language without accent, factual like a navigation voice, not cheerful, not promotional.",
    "warm": "A woman around thirty, relaxed and natural, slightly warm but factual, medium low pitch, close and dry studio sound, clear pronunciation without accent, no exaggeration.",
}
out = sys.argv[1]
os.makedirs(out, exist_ok=True)
model = Qwen3TTSModel.from_pretrained("Qwen/Qwen3-TTS-12Hz-1.7B-VoiceDesign", device_map="cpu", dtype=torch.float32)
for name, instruct in VOICES.items():
    for language, text in LINES.items():
        torch.manual_seed(7)
        waves, rate = model.generate_voice_design(text=text, instruct=instruct, language={"de": "German", "en": "English"}[language])
        sf.write(f"{out}/qwen-{name}-{language}.wav", waves[0], rate)
        print(name, language, len(waves[0]) / rate, flush=True)
