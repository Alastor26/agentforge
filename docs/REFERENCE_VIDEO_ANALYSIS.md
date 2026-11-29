# Reference Video Analysis — quality benchmark

**File:** `C:\Users\hp\Downloads\Boy_writing_and_cat_sleeping_a76a8530_1080p.mp4`
**Origin:** generated with Google Flow (reference only — not a dependency)

All numbers below were measured locally with FFprobe / FFmpeg frame extraction,
not inferred from a description.

---

## 1. Technical facts (ffprobe)

| Property | Value |
|---|---|
| Resolution | 1920 × 1080 |
| Aspect | 16:9 |
| Frame rate | 24 fps (`24/1`) |
| Frame count | 190 |
| Container duration | 7.930 s |
| Video codec | H.264 |
| Bitrate | 5.71 Mbps |
| Audio codec | AAC, 48 kHz, stereo |
| Audio duration | 7.79 s |

## 2. Audio characteristics (ebur128 + astats)

| Metric | Value |
|---|---|
| Integrated loudness | **−39.5 LUFS** |
| Loudness range (LRA) | **5.2 LU** |
| True peak | −7.9 dBFS |
| RMS level | −42.3 dB |

**Interpretation:** the clip's audio is quiet room tone — a faint ambient bed,
not a music track. It is deliberately unobtrusive. Our own productions run at
−17.2 LUFS with LRA 1.7, i.e. much louder and far flatter. Loudness is fine for
YouTube; the missing dynamic range is not.

## 3. Motion profile

Method: downscale every frame to 240×135, compute mean absolute difference
between consecutive frames.

| Metric | Reference | Our 13.3 s loop |
|---|---|---|
| Mean frame difference | 0.735 | 0.751 |
| Median | 0.703 | 0.708 |
| p95 | 1.225 | 1.251 |
| Max | 1.717 | 1.697 |
| Near-static frames (<0.5) | 31 / 189 | 49 / 319 |
| Motion peaks | 4.50 s, 3.46 s, 5.29 s, 3.17 s | 3.25 s, 9.92 s, 8.88 s |

**Key finding:** total motion energy is essentially identical. The reference does
not move *more* — it moves *coherently*. Ours distributes motion across warped
regions; the reference moves one articulated body plus a page.

## 4. What the reference actually does

- **0.0–3.2 s** — writing. Pen stays gripped, wrist rotates, forearm follows,
  shoulder barely moves. Head fixed on the page.
- **3.2–5.3 s** — page turn. Hand leaves the page, lifts the sheet, the paper
  bends along a curve, settles, hand returns. Motion peaks cluster here.
- **5.3–7.9 s** — resumed writing, slower. Blink around 6 s.
- **Throughout** — rain only inside the window mask, falling at a consistent
  angle; steam from the mug drifting; cat motionless apart from breathing.
- **Camera** — completely locked. No pan, no zoom, no parallax.

## 5. Composition inventory

Anime male student, dark hair, navy clothing, over-ear headphones, wooden desk,
laptop (left), open books, notebook + pen, warm desk lamp (top-left), mug with
steam, sleeping calico cat on a plaid cushion (right), window with rainy night
city, cool blue exterior vs warm amber interior, foreground foliage (bottom-right).

## 6. Gap analysis vs our output

| Criterion | Reference | Ours | Verdict |
|---|---|---|---|
| Character movement | articulated, connected | mesh warp of a flat patch | **fails** |
| Pen/hand interaction | grip maintained, tip on paper | pen ghosts, grip shears | **fails** |
| Page turn | present, physical | absent | **fails** |
| Environmental realism | rain masked, steam drifting | present, comparable | passes |
| Stillness | long, natural | present | passes |
| Camera | locked | locked | passes |
| Scene consistency | single world | single world | passes |
| Loop suitability | n/a (single shot) | 13.3 s, repeats 22× | **fails** for long streams |

## 7. What "good enough" requires

1. The pen must never separate from the fingers — this alone removes the
   "warped bitmap" tell.
2. At least one physically plausible secondary action per minute (page turn,
   posture shift, sip) so the loop is not a metronome.
3. Motion amplitude *lower* than ours, not higher. The reference is restrained.
4. 30 fps throughout, one frame rate everywhere.

## 8. Reproduction commands

```powershell
# technical probe
ffprobe -v error -show_entries format=duration,size,bit_rate `
  -show_entries stream=codec_type,codec_name,width,height,r_frame_rate,nb_frames `
  -of default=noprint_wrappers=1 "C:\Users\hp\Downloads\Boy_writing_and_cat_sleeping_a76a8530_1080p.mp4"

# contact sheet, 1 fps
ffmpeg -y -i "<ref>" -vf "fps=1,scale=960:-1,tile=4x2" -frames:v 1 ref_sheet.png

# loudness
ffmpeg -hide_banner -nostats -i "<ref>" -af ebur128=peak=true -f null -
```
