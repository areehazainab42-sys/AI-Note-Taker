## Multilingual Whisper (faster-whisper) API

This folder contains a minimal Python CLI + API to evaluate **server-side Whisper** transcription quality (multilingual) using **faster-whisper** (CTranslate2).

### What you get

- **`transcribe_test.py`**: local script to transcribe a file and print detected language, transcript, and timings (supports `--task translate` and `--language` override).
- **`app.py`**: FastAPI server with:
  - `GET /health`
  - `POST /transcribe` for multipart audio upload

---

## Install

Create a virtualenv (recommended) and install dependencies:

```bash
python -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
```

### ffmpeg note (important)

Whisper/faster-whisper can accept many audio/video formats, but for some formats **you need `ffmpeg` available** on the system.

- macOS (Homebrew):

```bash
brew install ffmpeg
```

- Ubuntu/Debian:

```bash
sudo apt-get update && sudo apt-get install -y ffmpeg
```

---

## Run local CLI test

Transcribe (auto language detect):

```bash
python transcribe_test.py /path/to/audio.m4a --model small
```

Translate to English:

```bash
python transcribe_test.py /path/to/audio.mp3 --model medium --task translate
```

Force language (skip detection):

```bash
python transcribe_test.py /path/to/audio.wav --language ja --model small
```

Tips:
- Set `WHISPER_DEVICE=cuda` to use GPU (if available).
- Set `WHISPER_COMPUTE_TYPE=float16` (typical for CUDA) or `int8` (typical for CPU).

---

## Run the API locally

```bash
uvicorn app:app --host 0.0.0.0 --port 8000
```

Health check:

```bash
curl http://localhost:8000/health
```

Transcribe upload:

```bash
curl -X POST "http://localhost:8000/transcribe" \
  -F "file=@/path/to/audio.m4a" \
  -F "task=transcribe" \
  -F "model_size=small" \
  -F "beam_size=5" \
  -F "vad_filter=true" \
  -F "return_segments=false"
```

Translate upload (to English):

```bash
curl -X POST "http://localhost:8000/transcribe" \
  -F "file=@/path/to/audio.m4a" \
  -F "task=translate" \
  -F "model_size=small"
```

Response fields:
- **`transcript`**: full text
- **`language`**: detected language code (or the language Whisper decided)
- **`language_probability`**: detection confidence
- **`duration_ms`**: estimated duration (from last segment end)
- **`segments`**: optional list of timestamped segments (when `return_segments=true`)
- **`timings_ms`**: upload/transcribe/total timing

---

## Deployment tips (Render / Railway / Fly.io)

General:
- Ensure the runtime image has **`ffmpeg` installed**.
- Persist model downloads by using a disk/cache volume if the platform supports it (otherwise cold starts will re-download models).
- If you have a GPU instance, set `WHISPER_DEVICE=cuda` and `WHISPER_COMPUTE_TYPE=float16`.

Example start command:

```bash
uvicorn app:app --host 0.0.0.0 --port $PORT
```

Docker (optional outline):
- Base on `python:3.11-slim`
- `apt-get install -y ffmpeg`
- `pip install -r requirements.txt`
- `CMD ["uvicorn","app:app","--host","0.0.0.0","--port","8080"]`

---

## Android integration notes

From Android, call `POST /transcribe` as **multipart/form-data** with:
- **field name**: `file`
- **filename**: keep the original extension if possible (helps ffmpeg)
- **content-type**: `audio/*` (or the actual mime type)

Suggested client behavior:
- Send `task=transcribe` for normal use, `task=translate` when you explicitly want English output.
- Omit `language` to allow auto-detection, or set it (e.g. `language=es`) to reduce detection mistakes for short clips.
- Start with `model_size=small` (fast) then compare with `medium` if you need higher quality.

