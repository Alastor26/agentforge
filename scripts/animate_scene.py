"""
Layered 2D Scene Animator v6.0 for AgentForge (Home Boy Lofi Study Streams)

Generates a non-repetitive 72-second multi-action animated master sequence (1920x1080 @ 24fps)
directly from a clean base illustration — NO looped user video clips, NO camera pan/zoom,
and ZERO dissolve/crossfade ghosts.

6 seamlessly neutral-anchored behavioral segments (exact 4.0s integer multiples = 72s total):
  1. [00..12s] Focused Writing A       — rhythmic handwriting, natural blinks, breathing
  2. [12..20s] Dreamy Window Thinking  — pen pauses, gentle head lift toward window, cat purr
  3. [20..28s] Sleepy Yawn & Stretch   — deep chest/shoulder rise, long dreamy squint, settle
  4. [28..40s] Focused Writing B       — fresh stroke cadence, watch-hand micro shift
  5. [40..52s] Notebook Page Turn      — open-notebook page lift wave + hand shift & settle
  6. [52..72s] Cat Stretch & Mug Sip   — cat belly stretch + ear twitch + coffee steam surge
"""

import argparse
import concurrent.futures
import math
import subprocess
import tempfile
import time
from pathlib import Path

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageEnhance, ImageFilter

WIDTH = 1920
HEIGHT = 1080
FPS = 24
ATMO_PERIOD_SEC = 4.0
ATMO_PERIOD_FRAMES = int(FPS * ATMO_PERIOD_SEC)  # 96 frames exact integer loop

WIN_X0 = int(0.51 * WIDTH)
WIN_X1 = WIDTH
WIN_Y0 = 0
WIN_Y1 = int(0.53 * HEIGHT)
WIN_W = WIN_X1 - WIN_X0
WIN_H = WIN_Y1 - WIN_Y0


class MeshElasticRegion:
    """Continuous C-compiled MESH grid elastic warp inside a bounding box (0 displacement on edges)."""

    def __init__(self, cx: float, cy: float, rx: float, ry: float, cols: int = 8, rows: int = 8):
        px = int(cx * WIDTH)
        py = int(cy * HEIGHT)
        hx = int(rx * WIDTH)
        hy = int(ry * HEIGHT)
        self.x0 = max(0, px - hx)
        self.y0 = max(0, py - hy)
        self.x1 = min(WIDTH, px + hx)
        self.y1 = min(HEIGHT, py + hy)
        self.rw = self.x1 - self.x0
        self.rh = self.y1 - self.y0
        self.cols = cols
        self.rows = rows

        self.nodes = []
        for r in range(rows + 1):
            row_nodes = []
            for c in range(cols + 1):
                lx = c * self.rw / cols
                ly = r * self.rh / rows
                if r == 0 or r == rows or c == 0 or c == cols:
                    w = 0.0
                else:
                    nx = (lx - self.rw * 0.5) / (self.rw * 0.5)
                    ny = (ly - self.rh * 0.5) / (self.rh * 0.5)
                    w = max(0.0, 1.0 - (nx * nx + ny * ny)) ** 2
                row_nodes.append((lx, ly, w))
            self.nodes.append(row_nodes)

    def apply_translation(self, frame: Image.Image, dx: float, dy: float, src_frame: Image.Image = None) -> None:
        if abs(dx) < 0.05 and abs(dy) < 0.05:
            return
        src = (src_frame or frame).crop((self.x0, self.y0, self.x1, self.y1))
        mesh = []
        for r in range(self.rows):
            for c in range(self.cols):
                x0, y0, w0 = self.nodes[r][c]
                x1, y1, w1 = self.nodes[r + 1][c]
                x2, y2, w2 = self.nodes[r + 1][c + 1]
                x3, y3, w3 = self.nodes[r][c + 1]
                mesh.append((
                    (int(round(x0)), int(round(y0)), int(round(x2)), int(round(y2))),
                    (
                        x0 - dx * w0, y0 - dy * w0,
                        x1 - dx * w1, y1 - dy * w1,
                        x2 - dx * w2, y2 - dy * w2,
                        x3 - dx * w3, y3 - dy * w3,
                    )
                ))
        warped = src.transform((self.rw, self.rh), Image.Transform.MESH, mesh, resample=Image.Resampling.BILINEAR)
        frame.paste(warped, (self.x0, self.y0))

    def apply_pivot(self, frame: Image.Image, pivot_nx: float, pivot_ny: float,
                    angle_rad: float, extra_dx: float = 0.0, extra_dy: float = 0.0,
                    src_frame: Image.Image = None) -> None:
        if abs(angle_rad) < 1e-4 and abs(extra_dx) < 0.05 and abs(extra_dy) < 0.05:
            return
        src = (src_frame or frame).crop((self.x0, self.y0, self.x1, self.y1))
        px = pivot_nx * WIDTH - self.x0
        py = pivot_ny * HEIGHT - self.y0
        mesh = []
        for r in range(self.rows):
            for c in range(self.cols):
                quad = []
                x0, y0, _ = self.nodes[r][c]
                x2, y2, _ = self.nodes[r + 1][c + 1]
                for lx, ly, w in (self.nodes[r][c], self.nodes[r + 1][c], self.nodes[r + 1][c + 1], self.nodes[r][c + 1]):
                    dx = (-(ly - py) * angle_rad + extra_dx) * w
                    dy = ((lx - px) * angle_rad + extra_dy) * w
                    quad.extend((lx - dx, ly - dy))
                mesh.append(((int(round(x0)), int(round(y0)), int(round(x2)), int(round(y2))), tuple(quad)))
        warped = src.transform((self.rw, self.rh), Image.Transform.MESH, mesh, resample=Image.Resampling.BILINEAR)
        frame.paste(warped, (self.x0, self.y0))


class MeshEyelidBlink:
    """Rigged eyelid blink that slides the real upper eyelid fold smoothly downward over the eye."""

    def __init__(self, eye_cx: float = 0.478, eye_cy: float = 0.315, rx: float = 0.018, ry: float = 0.015):
        px = int(eye_cx * WIDTH)
        py = int(eye_cy * HEIGHT)
        hx = int(rx * WIDTH)
        hy = int(ry * HEIGHT)
        self.x0 = px - hx
        self.y0 = py - hy
        self.x1 = px + hx
        self.y1 = py + hy
        self.rw = self.x1 - self.x0
        self.rh = self.y1 - self.y0
        self.cols = 6
        self.rows = 6

    def apply(self, frame: Image.Image, amount: float) -> None:
        if amount < 0.02:
            return
        src = frame.crop((self.x0, self.y0, self.x1, self.y1))
        mesh = []
        for r in range(self.rows):
            for c in range(self.cols):
                lx0 = c * self.rw / self.cols
                ly0 = r * self.rh / self.rows
                lx2 = (c + 1) * self.rw / self.cols
                ly2 = (r + 1) * self.rh / self.rows

                def disp(lx, ly):
                    if r == 0 or r == self.rows or c == 0 or c == self.cols:
                        return (lx, ly)
                    nx = (lx - self.rw * 0.5) / (self.rw * 0.5)
                    ny = (ly - self.rh * 0.48) / (self.rh * 0.5)
                    if ny > 0.35:
                        return (lx, ly)
                    w = max(0.0, 1.0 - nx * nx) * max(0.0, 1.0 - ((ny - 0.05) / 0.55) ** 2)
                    return (lx, ly - 12.0 * amount * w)

                sx0, sy0 = disp(lx0, ly0)
                sx1, sy1 = disp(lx0, ly2)
                sx2, sy2 = disp(lx2, ly2)
                sx3, sy3 = disp(lx2, ly0)
                mesh.append(((int(round(lx0)), int(round(ly0)), int(round(lx2)), int(round(ly2))),
                             (sx0, sy0, sx1, sy1, sx2, sy2, sx3, sy3)))
        warped = src.transform((self.rw, self.rh), Image.Transform.MESH, mesh, resample=Image.Resampling.BILINEAR)
        frame.paste(warped, (self.x0, self.y0))


def build_window_alpha_mask() -> Image.Image:
    y, x = np.mgrid[WIN_Y0:WIN_Y1, WIN_X0:WIN_X1]
    window_box = ((x >= 0.52 * WIDTH) & (x <= 0.99 * WIDTH) & (y <= 0.49 * HEIGHT)).astype(np.float32)
    head_excl_x = (x - 0.515 * WIDTH) / (0.105 * WIDTH)
    head_excl_y = (y - 0.275 * HEIGHT) / (0.20 * HEIGHT)
    not_head = ((head_excl_x ** 2 + head_excl_y ** 2) > 1.0).astype(np.float32)
    raw = window_box * not_head
    return Image.fromarray((raw * 255).astype(np.uint8), mode="L").filter(ImageFilter.GaussianBlur(10))


def build_ellipse_l_mask(w: int, h: int, blur: float) -> Image.Image:
    y, x = np.mgrid[0:h, 0:w]
    nx = (x - w * 0.5) / (w * 0.5)
    ny = (y - h * 0.5) / (h * 0.5)
    raw = np.clip(1.0 - np.clip((np.sqrt(nx * nx + ny * ny) - 0.2) / 0.8, 0.0, 1.0), 0.0, 1.0)
    return Image.fromarray((raw * 255).astype(np.uint8), mode="L").filter(ImageFilter.GaussianBlur(blur))


def draw_window_atmosphere(local_frame_idx: int, win_mask_l: Image.Image, scene_id: str,
                           rain_drops: list, petals: list, golden_particles: list) -> Image.Image:
    layer = Image.new("RGBA", (WIN_W, WIN_H), (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    # Continuous exact 4.0s wrap so every multiple-of-4s segment aligns with ZERO jump
    t = (local_frame_idx % ATMO_PERIOD_FRAMES) / ATMO_PERIOD_FRAMES

    if "spring" in scene_id or "morning" in scene_id:
        for x0, y0, size, speed, phase in petals:
            y_curr = (y0 + t * speed * WIN_H) % WIN_H
            x_curr = (x0 + math.sin(2.0 * math.pi * (t + phase)) * 24.0 - t * speed * 120.0) % WIN_W
            alpha = int(145 + 40 * math.sin(2.0 * math.pi * (t + phase)))
            draw.ellipse([x_curr, y_curr, x_curr + size, y_curr + size * 0.62], fill=(255, 198, 216, alpha))
    elif "golden" in scene_id or "evening" in scene_id or "summer" in scene_id:
        for x0, y0, r, speed, phase in golden_particles:
            y_curr = (y0 - t * speed * WIN_H) % WIN_H
            x_curr = (x0 + math.sin(2.0 * math.pi * (t + phase)) * 16.0) % WIN_W
            alpha = int(75 + 40 * math.sin(2.0 * math.pi * (t + phase)))
            draw.ellipse([x_curr - r, y_curr - r, x_curr + r, y_curr + r], fill=(255, 222, 130, alpha))
    else:
        for x0, y0, length, speed, alpha in rain_drops:
            y_curr = (y0 + t * speed * WIN_H) % WIN_H
            x_curr = (x0 - y_curr * 0.14) % WIN_W
            draw.line([(x_curr, y_curr), (x_curr - length * 0.14, y_curr + length)], fill=(190, 222, 250, alpha), width=2)

    layer.putalpha(ImageChops.multiply(layer.getchannel("A"), win_mask_l))
    return layer


def draw_steam_box(local_frame_idx: int, intensity: float = 1.0, mug_x: float = 0.296, mug_y: float = 0.582):
    cx = mug_x * WIDTH
    cy = mug_y * HEIGHT
    bx0, by0 = max(0, int(cx - 85)), max(0, int(cy - 155))
    bx1, by1 = min(WIDTH, int(cx + 85)), min(HEIGHT, int(cy + 25))
    bw, bh = bx1 - bx0, by1 - by0
    layer = Image.new("RGBA", (bw, bh), (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    t = (local_frame_idx % ATMO_PERIOD_FRAMES) / ATMO_PERIOD_FRAMES
    lcx = cx - bx0
    lcy = cy - by0
    for wisp in range(5):
        phase = (t + wisp * 0.20) % 1.0
        y_pos = lcy - phase * (115.0 + 12.0 * (intensity - 1.0))
        x_pos = (
            lcx
            + math.sin(2.0 * math.pi * (phase * 1.5 + wisp * 0.25)) * 12.0
            + math.cos(2.0 * math.pi * (phase * 0.8 + wisp * 0.4)) * 5.0
        )
        alpha = min(140, int(math.sin(math.pi * phase) * 52 * intensity))
        r = 9 + phase * 18
        draw.ellipse([x_pos - r, y_pos - r * 0.65, x_pos + r, y_pos + r * 0.65], fill=(248, 244, 238, alpha))
    return layer.filter(ImageFilter.GaussianBlur(7)), (bx0, by0)


def apply_glow_box(frame: Image.Image, box: tuple, mask_l: Image.Image, factor: float) -> None:
    if abs(factor - 1.0) < 1e-3:
        return
    crop = frame.crop(box)
    lit = ImageEnhance.Brightness(crop).enhance(factor)
    frame.paste(Image.composite(lit, crop, mask_l), (box[0], box[1]))


def bell(u: float) -> float:
    """Smooth zero-at-endpoints bell curve: f(0)=0, f(1)=0, f'(0)=0, f'(1)=0."""
    return math.sin(math.pi * max(0.0, min(1.0, u))) ** 2


def render_behavior_segment(args_tuple) -> str:
    """Worker function (runs cleanly across CPU cores via ProcessPoolExecutor)."""
    seg_idx, behavior, dur_sec, input_path_str, out_seg_str, scene_id, ffmpeg_exe = args_tuple
    t0 = time.time()
    base = Image.open(input_path_str).convert("RGB").resize((WIDTH, HEIGHT), Image.Resampling.LANCZOS)

    torso_mesh = MeshElasticRegion(cx=0.610, cy=0.680, rx=0.145, ry=0.240, cols=8, rows=8)
    shoulder_mesh = MeshElasticRegion(cx=0.595, cy=0.495, rx=0.140, ry=0.075, cols=6, rows=6)
    head_mesh = MeshElasticRegion(cx=0.500, cy=0.275, rx=0.120, ry=0.190, cols=8, rows=8)
    eyelid_blink = MeshEyelidBlink(eye_cx=0.478, eye_cy=0.315, rx=0.018, ry=0.015)
    hand_mesh = MeshElasticRegion(cx=0.365, cy=0.675, rx=0.065, ry=0.085, cols=6, rows=6)
    left_hand_mesh = MeshElasticRegion(cx=0.405, cy=0.765, rx=0.070, ry=0.048, cols=6, rows=6)
    page_mesh = MeshElasticRegion(cx=0.305, cy=0.875, rx=0.115, ry=0.085, cols=6, rows=6)
    cat_mesh = MeshElasticRegion(cx=0.875, cy=0.605, rx=0.095, ry=0.075, cols=6, rows=6)
    cat_ear_mesh = MeshElasticRegion(cx=0.812, cy=0.568, rx=0.025, ry=0.025, cols=4, rows=4)
    fg_leaf_bot_mesh = MeshElasticRegion(cx=0.890, cy=0.880, rx=0.150, ry=0.150, cols=6, rows=6)
    fg_leaf_top_mesh = MeshElasticRegion(cx=0.945, cy=0.330, rx=0.090, ry=0.190, cols=6, rows=6)

    lamp_box = (int(0.08 * WIDTH), int(0.10 * HEIGHT), int(0.42 * WIDTH), int(0.52 * HEIGHT))
    lamp_mask_l = build_ellipse_l_mask(lamp_box[2] - lamp_box[0], lamp_box[3] - lamp_box[1], blur=30)
    lap_box = (int(0.12 * WIDTH), int(0.47 * HEIGHT), int(0.28 * WIDTH), int(0.75 * HEIGHT))
    lap_mask_l = build_ellipse_l_mask(lap_box[2] - lap_box[0], lap_box[3] - lap_box[1], blur=14)
    win_mask_l = build_window_alpha_mask()

    rng = np.random.default_rng(42)
    rain_drops = [
        (float(rng.uniform(0, WIN_W)), float(rng.uniform(0, WIN_H)), float(rng.uniform(18, 34)),
         float(rng.choice([1.0, 2.0])), int(rng.integers(55, 115)))
        for _ in range(55)
    ]
    petals = [
        (float(rng.uniform(0, WIN_W)), float(rng.uniform(0, WIN_H)), float(rng.uniform(10, 16)),
         float(rng.choice([1.0, 2.0])), float(rng.uniform(0, 1.0)))
        for _ in range(24)
    ]
    golden_particles = [
        (float(rng.uniform(0, WIN_W)), float(rng.uniform(0, WIN_H)), float(rng.uniform(2.5, 5.0)),
         float(rng.choice([1.0, 2.0])), float(rng.uniform(0, 1.0)))
        for _ in range(32)
    ]

    seg_frames = FPS * dur_sec
    cmd = [
        ffmpeg_exe, "-y",
        "-f", "rawvideo", "-vcodec", "rawvideo", "-pix_fmt", "rgb24",
        "-s", f"{WIDTH}x{HEIGHT}", "-r", str(FPS), "-i", "-",
        "-c:v", "libx264", "-preset", "veryfast", "-crf", "16",
        "-pix_fmt", "yuv420p",
        out_seg_str,
    ]
    proc = subprocess.Popen(cmd, stdin=subprocess.PIPE, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, bufsize=8 * 1024 * 1024)

    try:
        for f in range(seg_frames):
            t = f / FPS
            u = f / seg_frames  # 0 .. <1, smooth return at endpoints
            env = bell(u)       # strictly 0 at t=0 and t=T

            # Integer 4s cycles so endpoints match base pose identically
            atmo_sin = math.sin(2.0 * math.pi * (t / 4.0))
            breath_char = math.tanh(atmo_sin * 1.8) * 0.85
            breath_cat = math.sin(2.0 * math.pi * (t / 4.0))
            leaf_sway = math.sin(2.0 * math.pi * (t / 4.0))
            lamp_pulse = 1.0 + 0.015 * atmo_sin
            laptop_pulse = 1.0 + 0.018 * math.sin(2.0 * math.pi * (t / 2.0))

            # Behavior-specific motion curves (all anchored strictly to 0 at u=0 and u=1!)
            torso_dy = -breath_char * 3.4
            shoulder_dy = -max(0.0, breath_char) * 2.0
            head_angle = breath_char * 0.004
            head_dy = breath_char * 1.4
            blink_amt = 0.0
            hand_rot = 0.0
            hand_dx = 0.0
            hand_dy = 0.0
            left_hand_dx = 0.0
            left_hand_dy = -breath_char * 0.8
            page_dx = 0.0
            page_dy = 0.0
            cat_dy = -breath_cat * 2.8
            ear_dx = 0.0
            steam_boost = 1.0

            if behavior == "write_a":
                wp = 2.0 * math.pi * (t / 3.0)
                hand_rot = (math.sin(wp) * 0.025 + math.sin(wp * 2.0) * 0.012) * env
                hand_dx = (math.sin(wp * 0.5) * 4.5 + math.cos(wp * 2.0) * 1.8) * env
                hand_dy = (math.sin(wp * 2.0) * 1.8) * env
                for bt in (3.2, 8.6):
                    d = abs(t - bt)
                    if d < 0.14:
                        blink_amt = max(blink_amt, math.cos(0.5 * math.pi * d / 0.14) ** 2)

            elif behavior == "think_window":
                # Smoothly raises gaze toward window & pauses pen cleanly
                look = bell((t - 1.2) / 5.6) if 1.2 <= t <= 6.8 else 0.0
                head_angle -= look * 0.024
                head_dy -= look * 3.2
                # Dreamy slow blink mid-thought
                d = abs(t - 4.0)
                if d < 0.35:
                    blink_amt = math.cos(0.5 * math.pi * d / 0.35) ** 2
                if 2.2 <= t <= 3.0:
                    ear_dx = bell((t - 2.2) / 0.8) * 3.5

            elif behavior == "yawn_stretch":
                # Deep chest + shoulder yawn lift & cozy eye squint
                yawn = bell((t - 1.4) / 5.2) if 1.4 <= t <= 6.6 else 0.0
                torso_dy -= yawn * 5.2
                shoulder_dy -= yawn * 5.8
                head_angle -= yawn * 0.028
                head_dy -= yawn * 4.0
                blink_amt = min(0.95, yawn * 1.1)
                hand_dy -= yawn * 2.5

            elif behavior == "write_b":
                wp = 2.0 * math.pi * (t / 2.4)
                hand_rot = (math.sin(wp) * 0.028 + math.cos(wp * 2.0) * 0.010) * env
                hand_dx = (math.sin(wp) * 4.8) * env
                hand_dy = (math.sin(wp * 2.0) * 2.0) * env
                left_hand_dx = math.sin(2.0 * math.pi * (t / 6.0)) * 2.0 * env
                for bt in (2.5, 6.4, 10.1):
                    d = abs(t - bt)
                    if d < 0.13:
                        blink_amt = max(blink_amt, math.cos(0.5 * math.pi * d / 0.13) ** 2)

            elif behavior == "page_turn":
                # Left hand reaches slightly down-left as open notebook page curls & settles
                turn = bell((t - 3.0) / 5.0) if 3.0 <= t <= 8.0 else 0.0
                left_hand_dx = -turn * 10.0
                left_hand_dy -= turn * 7.5
                page_dx = -turn * 6.5
                page_dy = -turn * 9.0
                hand_dy -= turn * 3.5
                d = abs(t - 5.2)
                if d < 0.16:
                    blink_amt = math.cos(0.5 * math.pi * d / 0.16) ** 2

            elif behavior == "cat_mug":
                # Writing pause + hand shift toward coffee mug + cat deep belly stretch & ear twitch
                sip = bell((t - 9.0) / 8.0) if 9.0 <= t <= 17.0 else 0.0
                hand_dx = -sip * 12.0
                hand_dy -= sip * 7.0
                head_angle += sip * 0.012
                steam_boost = 1.0 + 0.55 * sip
                stretch = bell((t - 3.0) / 6.0) if 3.0 <= t <= 9.0 else 0.0
                cat_dy -= stretch * 4.2
                if 4.5 <= t <= 5.5:
                    ear_dx = bell(t - 4.5) * 4.0
                if 13.0 <= t <= 14.0:
                    ear_dx = bell(t - 13.0) * 3.5
                wp = 2.0 * math.pi * (t / 3.0)
                idle_write = bell(t / 7.5) if t <= 7.5 else 0.0
                hand_rot += math.sin(wp) * 0.020 * idle_write

            frame = base.copy()

            torso_mesh.apply_translation(frame, dx=0.0, dy=torso_dy, src_frame=base)
            shoulder_mesh.apply_translation(frame, dx=0.0, dy=shoulder_dy, src_frame=base)
            head_mesh.apply_pivot(frame, pivot_nx=0.555, pivot_ny=0.405,
                                  angle_rad=head_angle, extra_dx=0.0, extra_dy=head_dy, src_frame=base)
            eyelid_blink.apply(frame, blink_amt)

            page_mesh.apply_translation(frame, dx=page_dx, dy=page_dy, src_frame=base)
            hand_mesh.apply_pivot(frame, pivot_nx=0.425, pivot_ny=0.710,
                                  angle_rad=hand_rot, extra_dx=hand_dx, extra_dy=hand_dy, src_frame=base)
            left_hand_mesh.apply_translation(frame, dx=left_hand_dx, dy=left_hand_dy, src_frame=base)

            cat_mesh.apply_translation(frame, dx=0.0, dy=cat_dy, src_frame=base)
            if abs(ear_dx) > 0.05:
                cat_ear_mesh.apply_translation(frame, dx=ear_dx, dy=-abs(ear_dx) * 0.4)

            fg_leaf_bot_mesh.apply_translation(frame, dx=leaf_sway * 3.6, dy=leaf_sway * 1.2, src_frame=base)
            fg_leaf_top_mesh.apply_translation(frame, dx=leaf_sway * 2.8, dy=-leaf_sway * 1.0, src_frame=base)

            apply_glow_box(frame, lamp_box, lamp_mask_l, lamp_pulse)
            apply_glow_box(frame, lap_box, lap_mask_l, laptop_pulse)

            atmo_rgba = draw_window_atmosphere(f, win_mask_l, scene_id, rain_drops, petals, golden_particles)
            win_patch = frame.crop((WIN_X0, WIN_Y0, WIN_X1, WIN_Y1)).convert("RGBA")
            frame.paste(Image.alpha_composite(win_patch, atmo_rgba).convert("RGB"), (WIN_X0, WIN_Y0))

            steam_rgba, (sx, sy) = draw_steam_box(f, intensity=steam_boost)
            sw, sh = steam_rgba.size
            mug_patch = frame.crop((sx, sy, sx + sw, sy + sh)).convert("RGBA")
            frame.paste(Image.alpha_composite(mug_patch, steam_rgba).convert("RGB"), (sx, sy))

            proc.stdin.write(frame.tobytes())

        proc.stdin.close()
        ret = proc.wait(timeout=300)
        if ret != 0:
            raise RuntimeError(f"Segment {seg_idx} ({behavior}) FFmpeg exit {ret}")
    finally:
        if proc.poll() is None:
            proc.kill()

    print(f"[{scene_id}] Segment {seg_idx + 1}/6 '{behavior}' ({dur_sec}s) rendered in {time.time() - t0:.1f}s", flush=True)
    return out_seg_str


def animate_scene_multi_action(input_path: Path, output_mp4: Path, layers_dir: Path, scene_id: str, ffmpeg_exe: str) -> None:
    t0 = time.time()
    layers_dir.mkdir(parents=True, exist_ok=True)
    output_mp4.parent.mkdir(parents=True, exist_ok=True)

    base = Image.open(input_path).convert("RGB").resize((WIDTH, HEIGHT), Image.Resampling.LANCZOS)
    base.save(layers_dir / "base_room.png")

    # 6 distinct segments totaling exact 72.0s (aligned to 72s foley timeline)
    schedule = [
        (0, "write_a", 12),
        (1, "think_window", 8),
        (2, "yawn_stretch", 8),
        (3, "write_b", 12),
        (4, "page_turn", 12),
        (5, "cat_mug", 20),
    ]

    with tempfile.TemporaryDirectory(prefix="agentforge-seg-") as tmp_dir:
        tmp = Path(tmp_dir)
        tasks = [
            (idx, beh, dur, str(input_path), str(tmp / f"seg_{idx}_{beh}.mp4"), scene_id, ffmpeg_exe)
            for idx, beh, dur in schedule
        ]
        workers = min(4, len(tasks))
        with concurrent.futures.ProcessPoolExecutor(max_workers=workers) as pool:
            seg_files = list(pool.map(render_behavior_segment, tasks))

        concat_txt = tmp / "concat.txt"
        concat_txt.write_text("\n".join(f"file '{Path(p).as_posix()}'" for p in seg_files), encoding="utf-8")

        subprocess.run([
            ffmpeg_exe, "-y",
            "-f", "concat", "-safe", "0",
            "-i", str(concat_txt),
            "-c", "copy",
            "-movflags", "+faststart",
            str(output_mp4),
        ], check=True)

    print(f"[animate_scene v6.0] 72s multi-action master saved ({time.time() - t0:.1f}s) -> {output_mp4}", flush=True)


def main():
    parser = argparse.ArgumentParser(description="Home Boy Multi-Action Scene Animator v6.0 (72s seamless sequence)")
    parser.add_argument("--input", required=True)
    parser.add_argument("--output", required=True)
    parser.add_argument("--layers-dir", required=True)
    parser.add_argument("--scene", required=True)
    parser.add_argument("--ffmpeg", default="ffmpeg")
    args = parser.parse_args()

    animate_scene_multi_action(Path(args.input), Path(args.output), Path(args.layers_dir), args.scene, args.ffmpeg)


if __name__ == "__main__":
    main()
