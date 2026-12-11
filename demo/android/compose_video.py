"""
Puts the screen recordings from record_demo.py into one captioned 1080p MP4.
The emulator only writes a frame when the screen changes, and reading the
screen between taps leaves long still gaps, so each still moment is capped.

Usage: python3 compose_video.py <recordings folder> <output.mp4>
"""
import json
import os
import subprocess
import sys
import tempfile

from PIL import Image, ImageChops, ImageDraw, ImageFont

SOURCE, OUT = sys.argv[1], sys.argv[2]
SIZE = (1920, 1080)
BACKGROUND, INK, MUTED = (245, 245, 247), (28, 28, 30), (110, 110, 115)
LONGEST_STILL, LAST_HOLD = 1.1, 1.8
PHONE_HEIGHT = 1000


def font(size, bold=False):
    name = "DejaVuSans-Bold.ttf" if bold else "DejaVuSans.ttf"
    return ImageFont.truetype(f"/usr/share/fonts/truetype/dejavu/{name}", size)


def wrap(draw, text, face, width):
    lines = [""]
    for word in text.split():
        trial = f"{lines[-1]} {word}".strip()
        if draw.textlength(trial, font=face) <= width or not lines[-1]:
            lines[-1] = trial
        else:
            lines.append(word)
    return lines


def caption_card(title, subtitle):
    card = Image.new("RGB", SIZE, BACKGROUND)
    draw = ImageDraw.Draw(card)
    y = 440
    for text, face, colour, gap in ((title, font(60, True), INK, 80), (subtitle, font(34), MUTED, 50)):
        for line in wrap(draw, text, face, 760):
            draw.text((920, y), line, font=face, fill=colour)
            y += gap
        y += 20
    return card


def title_card():
    card = Image.new("RGB", SIZE, BACKGROUND)
    draw = ImageDraw.Draw(card)
    draw.text((960, 480), "FITTMM", font=font(130, True), fill=INK, anchor="mm")
    draw.text((960, 610), "Plan your week. Log every set. Watch your volume climb.",
              font=font(40), fill=MUTED, anchor="mm")
    return card


def frame_times(path):
    out = subprocess.run(["ffprobe", "-v", "error", "-select_streams", "v:0", "-show_entries",
                          "frame=pts_time", "-of", "csv=p=0", path], capture_output=True, text=True, check=True)
    return [float(line.strip().strip(",")) for line in out.stdout.split() if line.strip(",")]


def changed(before, after):
    """Whether more than a cursor's worth of pixels differ."""
    difference = ImageChops.difference(before, after).point(lambda v: 255 if v > 40 else 0)
    return difference.histogram()[255] > 30


def main():
    with open(os.path.join(SOURCE, "segments.json"), encoding="utf-8") as listing:
        segments = json.load(listing)
    work = tempfile.mkdtemp()
    entries = []

    title = os.path.join(work, "title.jpg")
    title_card().save(title, quality=95)
    entries.append((title, 3.0))

    for number, segment in enumerate(segments):
        folder = os.path.join(work, str(number))
        os.makedirs(folder)
        card = caption_card(segment["title"], segment["subtitle"])
        kept, shots, total = [], [], 0
        for take, recording in enumerate(segment["files"]):
            path = os.path.join(SOURCE, recording)
            # A recording stopped before the screen ever changed has no frames to read
            if not os.path.exists(path) or os.path.getsize(path) == 0:
                print(f"{recording}: empty, skipped", flush=True)
                continue
            try:
                times = frame_times(path)
                subprocess.run(["ffmpeg", "-v", "error", "-r", "30", "-i", path, "-fps_mode", "passthrough", "-q:v", "2",
                                os.path.join(folder, f"raw{take:02d}-%06d.jpg")], check=True)
            except subprocess.CalledProcessError as error:
                print(f"{recording}: couldn't be read, skipped ({error.stderr})", flush=True)
                continue
            frames = sorted(f for f in os.listdir(folder) if f.startswith(f"raw{take:02d}-"))
            count = min(len(frames), len(times))
            total += count
            for index in range(count):
                gap = LAST_HOLD if index + 1 == count else times[index + 1] - times[index]
                shots.append((frames[index], gap))
        # A blinking text cursor redraws the screen twice a second, so frames that
        # barely differ count as one still moment, and every still moment is capped
        owed, first, still = 0.0, None, 0.0
        for index, (name, gap) in enumerate(shots):
            thumb = Image.open(os.path.join(folder, name)).convert("L").resize((270, 600), Image.BILINEAR)
            if first is None or changed(first, thumb):
                first, still = thumb, 0.0
            gap = max(0.0, min(gap, LONGEST_STILL - still))
            still += gap
            owed += gap
            # Sample at most 30 a second
            if owed >= 1 / 30 or index + 1 == len(shots):
                kept.append((name, max(owed, 1 / 30)))
                owed = 0.0
        for index, (name, duration) in enumerate(kept):
            screen = Image.open(os.path.join(folder, name)).convert("RGB")
            width = round(screen.width * PHONE_HEIGHT / screen.height)
            canvas = card.copy()
            left, top = 340, (SIZE[1] - PHONE_HEIGHT) // 2
            ImageDraw.Draw(canvas).rounded_rectangle(
                [left - 12, top - 12, left + width + 12, top + PHONE_HEIGHT + 12], radius=36, fill=(20, 20, 22))
            canvas.paste(screen.resize((width, PHONE_HEIGHT), Image.LANCZOS), (left, top))
            out = os.path.join(folder, f"out{index:06d}.jpg")
            canvas.save(out, quality=92)
            entries.append((out, duration))
        if not kept:
            sys.exit(f"Nothing usable was recorded for: {segment['title']}")
        print(f"{segment['title']}: {total} frames, {sum(d for _, d in kept):.1f}s", flush=True)

    playlist = os.path.join(work, "list.txt")
    with open(playlist, "w") as out:
        for path, duration in entries:
            out.write(f"file '{path}'\nduration {duration:.4f}\n")
        out.write(f"file '{entries[-1][0]}'\n")
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "concat", "-safe", "0", "-i", playlist,
                    "-vf", "fps=30,format=yuv420p", "-c:v", "libx264", "-preset", "slow", "-crf", "23",
                    "-movflags", "+faststart", OUT], check=True)


if __name__ == "__main__":
    main()
