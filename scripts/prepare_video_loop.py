"""
Prepares a clean, watermark-free, audio-stripped, mathematically seamless animated MP4 loop
from a reference AI-generated study video (e.g., Boy_writing_and_cat_sleeping_1080p.mp4).

Also extracts clean base_room.png and overlay inspection PNGs into assets/animations/layers/<scene>/.
"""

import argparse
import json
import subprocess
from pathlib import Path


def probe_duration(ffprobe_exe: str, input_video: Path) -> float:
    cmd = [
        ffprobe_exe, "-v", "quiet", "-print_format", "json",
        "-show_format", str(input_video)
    ]
    out = subprocess.check_output(cmd, text=True)
    data = json.loads(out)
    return float(data["format"]["duration"])


def prepare_loop(
    input_video: Path,
    output_mp4: Path,
    layers_dir: Path,
    ffmpeg_exe: str,
    ffprobe_exe: str,
    overlap_sec: float = 1.25,
    remove_sparkle_watermark: bool = True,
) -> None:
    output_mp4.parent.mkdir(parents=True, exist_ok=True)
    layers_dir.mkdir(parents=True, exist_ok=True)

    dur = probe_duration(ffprobe_exe, input_video)
    overlap = min(overlap_sec, dur * 0.25)
    body_dur = dur - overlap
    xfade_offset = max(0.5, body_dur - overlap)

    # Watermark sparkle in bottom-right corner sits around x=1700..1865, y=862..990 at 1920x1080
    delogo = "delogo=x=1700:y=862:w=165:h=128:show=0," if remove_sparkle_watermark else ""

    # Build a single mathematically seamless loop of duration `body_dur`,
    # then duplicate once so output is ~13.3s (plays nicely as standalone preview too)
    filter_complex = (
        f"[0:v]{delogo}scale=1920:1080:flags=lanczos,fps=24,format=yuv420p[src];"
        f"[src]split=2[s1][s2];"
        f"[s1]trim=start={overlap:.4f}:end={dur:.4f},setpts=PTS-STARTPTS[main];"
        f"[s2]trim=start=0:end={overlap:.4f},setpts=PTS-STARTPTS[head];"
        f"[main][head]xfade=transition=fade:duration={overlap:.4f}:offset={xfade_offset:.4f}[loop1];"
        f"[loop1]split=2[l1][l2];"
        f"[l1][l2]concat=n=2:v=1:a=0[vout]"
    )

    cmd = [
        ffmpeg_exe, "-y",
        "-i", str(input_video),
        "-filter_complex", filter_complex,
        "-map", "[vout]",
        "-an",
        "-c:v", "libx264",
        "-preset", "medium",
        "-crf", "16",
        "-pix_fmt", "yuv420p",
        "-movflags", "+faststart",
        str(output_mp4),
    ]
    subprocess.run(cmd, check=True)

    # Extract clean frame 0 as base_room.png for reference
    base_cmd = [
        ffmpeg_exe, "-y",
        "-i", str(output_mp4),
        "-frames:v", "1",
        str(layers_dir / "base_room.png"),
        "-loglevel", "error",
    ]
    subprocess.run(base_cmd, check=True)
    print(f"Prepared seamless watermark-free loop ({body_dur * 2:.2f}s @ 1080p24) -> {output_mp4}")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--input", required=True)
    parser.add_argument("--output", required=True)
    parser.add_argument("--layers-dir", required=True)
    parser.add_argument("--ffmpeg", default="ffmpeg")
    parser.add_argument("--ffprobe", default="ffprobe")
    parser.add_argument("--no-delogo", action="store_true")
    args = parser.parse_args()

    prepare_loop(
        Path(args.input),
        Path(args.output),
        Path(args.layers_dir),
        args.ffmpeg,
        args.ffprobe,
        remove_sparkle_watermark=not args.no_delogo,
    )


if __name__ == "__main__":
    main()
