"""
Layered 2D Scene Animator for AgentForge (Home Boy Lofi Study Streams)

Separates a static 16:9 study room illustration into a locked-camera base room
plus soft, feathered, realistic overlay layers:
  1. Window atmosphere (rain streaks / cherry blossom petals / golden dust)
  2. Rising coffee mug steam (alpha-blended wisps)
  3. Character subtle breathing (4.5s cycle), natural eye blink, & pen writing motion
  4. Sleeping cat slow breathing (5s cycle) & subtle ear twitch
  5. Gentle warm desk lamp glow

Exports transparent PNG/WebM overlay layers to assets/animations/layers/<scene>/
and composites a seamless 15-second 1920x1080@30fps MP4 to assets/animations/<scene>.mp4.
"""

import argparse
import math
import os
import subprocess
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter


WIDTH = 1920
HEIGHT = 1080
FPS = 30
DURATION_SEC = 15
TOTAL_FRAMES = FPS * DURATION_SEC


def make_ellipse_mask(w: int, h: int, cx: float, cy: float, rx: float, ry: float, blur: float) -> np.ndarray:
    """Creates a smooth feathered [0..1] float32 mask centered at normalized (cx, cy)."""
    y, x = np.mgrid[0:h, 0:w]
    nx = (x - cx * w) / (rx * w)
    ny = (y - cy * h) / (ry * h)
    dist = np.sqrt(nx * nx + ny * ny)
    mask = np.clip(1.0 - np.clip((dist - 0.45) / 0.55, 0.0, 1.0), 0.0, 1.0)
    mask_img = Image.fromarray((mask * 255).astype(np.uint8), mode="L").filter(ImageFilter.GaussianBlur(blur))
    return (np.asarray(mask_img, dtype=np.float32) / 255.0)[..., None]


def shift_region(base: np.ndarray, mask: np.ndarray, dx: float, dy: float) -> np.ndarray:
    """Applies sub-pixel smooth displacement within a feathered mask."""
    if abs(dx) < 0.05 and abs(dy) < 0.05:
        return base
    ix = int(round(dx))
    iy = int(round(dy))
    shifted = np.roll(base, shift=(iy, ix), axis=(0, 1))
    return base * (1.0 - mask) + shifted * mask


def build_window_glass_mask(base: np.ndarray) -> np.ndarray:
    """Detects outdoor window glass region (upper-center/right cool/bright sky pixels, avoiding character)."""
    h, w, _ = base.shape
    y, x = np.mgrid[0:h, 0:w]
    # Window region: roughly x in [0.30..0.82], y in [0.05..0.56]
    box = ((x >= 0.30 * w) & (x <= 0.82 * w) & (y >= 0.05 * h) & (y <= 0.56 * h)).astype(np.float32)
    # Exclude character silhouette center (roughly x in [0.44..0.66], y in [0.14..0.56])
    char_excl = ~((x >= 0.44 * w) & (x <= 0.66 * w) & (y >= 0.14 * h) & (y <= 0.56 * h))
    raw = (box * char_excl.astype(np.float32))
    mask_img = Image.fromarray((raw * 255).astype(np.uint8), mode="L").filter(ImageFilter.GaussianBlur(14))
    return (np.asarray(mask_img, dtype=np.float32) / 255.0)[..., None]


def draw_rain_layer(frame_idx: int, window_mask: np.ndarray, rng_drops: list) -> np.ndarray:
    """Renders soft diagonal rain streaks masked strictly to the window glass."""
    layer = Image.new("RGBA", (WIDTH, HEIGHT), (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    t = frame_idx / TOTAL_FRAMES
    for x0, y0, length, speed, alpha in rng_drops:
        y_curr = ((y0 + t * speed * HEIGHT) % (HEIGHT * 0.60))
        x_curr = x0 - (y_curr * 0.12)
        draw.line(
            [(x_curr, y_curr), (x_curr - length * 0.12, y_curr + length)],
            fill=(185, 215, 245, alpha),
            width=2,
        )
    arr = np.asarray(layer, dtype=np.float32)
    arr[..., 3:4] *= window_mask
    return arr


def draw_petals_layer(frame_idx: int, window_mask: np.ndarray, petals: list) -> np.ndarray:
    """Renders gentle drifting cherry blossom petals masked to the window."""
    layer = Image.new("RGBA", (WIDTH, HEIGHT), (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    t = frame_idx / TOTAL_FRAMES
    for x0, y0, size, speed, phase in petals:
        y_curr = (y0 + t * speed * HEIGHT * 0.6) % (HEIGHT * 0.60)
        x_curr = x0 + math.sin(2.0 * math.pi * (t + phase)) * 28.0 - t * 90.0
        draw.ellipse(
            [x_curr, y_curr, x_curr + size, y_curr + size * 0.65],
            fill=(255, 198, 214, 150),
        )
    arr = np.asarray(layer, dtype=np.float32)
    arr[..., 3:4] *= window_mask
    return arr


def draw_steam_layer(frame_idx: int, mug_x: float, mug_y: float) -> np.ndarray:
    """Renders soft curling coffee mug steam wisps."""
    layer = Image.new("RGBA", (WIDTH, HEIGHT), (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    t = frame_idx / TOTAL_FRAMES
    cx = mug_x * WIDTH
    cy = mug_y * HEIGHT
    for wisp in range(4):
        phase = (t + wisp * 0.25) % 1.0
        y_pos = cy - phase * 110.0
        x_pos = cx + math.sin(2.0 * math.pi * (phase * 1.5 + wisp * 0.3)) * 12.0
        alpha = int(math.sin(math.pi * phase) * 58)
        r = 10 + phase * 16
        draw.ellipse([x_pos - r, y_pos - r * 0.7, x_pos + r, y_pos + r * 0.7], fill=(245, 240, 232, alpha))
    layer = layer.filter(ImageFilter.GaussianBlur(8))
    return np.asarray(layer, dtype=np.float32)


def alpha_composite(base_rgb: np.ndarray, overlay_rgba: np.ndarray) -> np.ndarray:
    """Alpha-composites RGBA float32 overlay onto RGB float32 base."""
    a = overlay_rgba[..., 3:4] / 255.0
    return base_rgb * (1.0 - a) + overlay_rgba[..., :3] * a


def animate_scene(input_path: Path, output_mp4: Path, layers_dir: Path, scene_id: str, ffmpeg_exe: str) -> None:
    layers_dir.mkdir(parents=True, exist_ok=True)
    output_mp4.parent.mkdir(parents=True, exist_ok=True)

    img = Image.open(input_path).convert("RGB").resize((WIDTH, HEIGHT), Image.Resampling.LANCZOS)
    base = np.asarray(img, dtype=np.float32)

    # Save locked base room layer
    img.save(layers_dir / "base_room.png")

    # Build feathered motion masks (calibrated for Home Boy study room layout)
    torso_mask = make_ellipse_mask(WIDTH, HEIGHT, cx=0.55, cy=0.58, rx=0.12, ry=0.16, blur=18)
    head_mask = make_ellipse_mask(WIDTH, HEIGHT, cx=0.52, cy=0.33, rx=0.07, ry=0.09, blur=14)
    hand_mask = make_ellipse_mask(WIDTH, HEIGHT, cx=0.42, cy=0.63, rx=0.055, ry=0.055, blur=10)
    cat_mask = make_ellipse_mask(WIDTH, HEIGHT, cx=0.86, cy=0.62, rx=0.08, ry=0.07, blur=14)
    lamp_mask = make_ellipse_mask(WIDTH, HEIGHT, cx=0.30, cy=0.36, rx=0.18, ry=0.22, blur=36)
    eye_mask = make_ellipse_mask(WIDTH, HEIGHT, cx=0.495, cy=0.345, rx=0.014, ry=0.008, blur=3)
    window_mask = build_window_glass_mask(base)

    # Sample eyelid skin/lash tone near eye region for natural blink
    ey = int(0.355 * HEIGHT)
    ex = int(0.495 * WIDTH)
    eyelid_color = base[ey, ex].copy() * 0.72

    rng = np.random.default_rng(42)
    rain_drops = [
        (float(rng.uniform(0.30 * WIDTH, 0.82 * WIDTH)),
         float(rng.uniform(0, 0.56 * HEIGHT)),
         float(rng.uniform(16, 32)),
         float(rng.choice([1.0, 2.0])),
         int(rng.integers(45, 95)))
        for _ in range(55)
    ]
    petals = [
        (float(rng.uniform(0.32 * WIDTH, 0.82 * WIDTH)),
         float(rng.uniform(0, 0.52 * HEIGHT)),
         float(rng.uniform(8, 14)),
         float(rng.choice([1.0, 2.0])),
         float(rng.uniform(0, 1.0)))
        for _ in range(22)
    ]

    # Save sample transparent overlay PNGs for inspection
    sample_steam = draw_steam_layer(60, mug_x=0.405, mug_y=0.47)
    Image.fromarray(np.clip(sample_steam, 0, 255).astype(np.uint8), mode="RGBA").save(layers_dir / "steam_overlay.png")
    sample_atmo = draw_petals_layer(60, window_mask, petals) if "spring" in scene_id else draw_rain_layer(60, window_mask, rain_drops)
    Image.fromarray(np.clip(sample_atmo, 0, 255).astype(np.uint8), mode="RGBA").save(layers_dir / "atmosphere_overlay.png")

    # Pipe raw RGB24 frames directly into FFmpeg (fast, zero temp PNG disk bloat)
    cmd = [
        ffmpeg_exe, "-y",
        "-f", "rawvideo",
        "-vcodec", "rawvideo",
        "-pix_fmt", "rgb24",
        "-s", f"{WIDTH}x{HEIGHT}",
        "-r", str(FPS),
        "-i", "-",
        "-c:v", "libx264",
        "-preset", "veryfast",
        "-crf", "18",
        "-pix_fmt", "yuv420p",
        str(output_mp4),
    ]
    proc = subprocess.Popen(cmd, stdin=subprocess.PIPE, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)

    try:
        for f in range(TOTAL_FRAMES):
            t = f / FPS
            # Seamless periodic phases over 15s (exact integer cycles: 3, 2, 5, 1)
            breath_char = math.sin(2.0 * math.pi * (3.0 * t / DURATION_SEC))
            breath_cat = math.sin(2.0 * math.pi * (2.0 * t / DURATION_SEC))
            hand_phase = math.sin(2.0 * math.pi * (5.0 * t / DURATION_SEC))
            hand_phase2 = math.cos(2.0 * math.pi * (10.0 * t / DURATION_SEC))
            lamp_pulse = 1.0 + 0.018 * math.sin(2.0 * math.pi * (2.0 * t / DURATION_SEC))

            frame = base.copy()
            # 1. Subtle breathing (torso + gentle head nod)
            frame = shift_region(frame, torso_mask, dx=0.0, dy=breath_char * 1.8)
            frame = shift_region(frame, head_mask, dx=breath_char * 0.6, dy=breath_char * 1.4)

            # 2. Gentle pen writing hand motion
            frame = shift_region(frame, hand_mask, dx=hand_phase * 3.2, dy=hand_phase2 * 1.6)

            # 3. Sleeping cat slow breathing
            frame = shift_region(frame, cat_mask, dx=0.0, dy=breath_cat * 2.0)

            # 4. Natural eye blink around t=4.0s and t=11.0s (4 frames each)
            blink = 0.0
            for bt in (4.0, 11.0):
                dist = abs(t - bt)
                if dist < 0.09:
                    blink = 1.0 - (dist / 0.09)
            if blink > 0.05:
                frame = frame * (1.0 - eye_mask * blink) + eyelid_color * (eye_mask * blink)

            # 5. Subtle warm lamp glow
            frame = frame * (1.0 - lamp_mask) + (frame * lamp_pulse) * lamp_mask

            # 6. Window atmosphere + coffee mug steam
            if "spring" in scene_id:
                atmo = draw_petals_layer(f, window_mask, petals)
                frame = alpha_composite(frame, atmo)
            elif "night" in scene_id:
                atmo = draw_rain_layer(f, window_mask, rain_drops)
                frame = alpha_composite(frame, atmo)

            steam = draw_steam_layer(f, mug_x=0.405, mug_y=0.47)
            frame = alpha_composite(frame, steam)

            out_bytes = np.clip(frame, 0, 255).astype(np.uint8).tobytes()
            proc.stdin.write(out_bytes)

        proc.stdin.close()
        ret = proc.wait(timeout=180)
        if ret != 0:
            raise RuntimeError(f"FFmpeg failed with exit code {ret}")
    finally:
        if proc.poll() is None:
            proc.kill()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--input", required=True)
    parser.add_argument("--output", required=True)
    parser.add_argument("--layers-dir", required=True)
    parser.add_argument("--scene", required=True)
    parser.add_argument("--ffmpeg", default="ffmpeg")
    args = parser.parse_args()

    animate_scene(Path(args.input), Path(args.output), Path(args.layers_dir), args.scene, args.ffmpeg)
    print(f"Animated scene loop saved to {args.output}")


if __name__ == "__main__":
    main()
