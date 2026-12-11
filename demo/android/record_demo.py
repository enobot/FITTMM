"""
Taps through the FITTMM Android app on an emulator while recording the
screen, for the demo video. Each part is its own screen recording with a
caption, which compose_video.py puts together. If a step fails, I save the
screen and what was on it, then carry on with the next part.

Usage: python3 record_demo.py <app-debug.apk> <output folder>
"""
import json
import os
import subprocess
import sys
import threading
import time
import traceback
import xml.etree.ElementTree as ET
from datetime import date, datetime, timedelta

APP = "com.fittmm.app"
# The account debug builds sign in to when they have no Google client ID
EMAIL = "test-account@example.com"
DAYS = ["Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"]

APK = sys.argv[1]
OUT = sys.argv[2]
WIDTH, HEIGHT = 1080, 2400
problems = []


# ---------- adb ----------

def adb(*args, check=True, timeout=90):
    result = subprocess.run(["adb", *args], capture_output=True, timeout=timeout)
    if check and result.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)} failed: {result.stderr.decode(errors='replace')}")
    return result.stdout


def shell(*args, check=True):
    return adb("shell", *args, check=check).decode(errors="replace")


def pause(seconds=1.2):
    time.sleep(seconds)


# ---------- reading the screen ----------

class Node:
    def __init__(self, attrs):
        self.id = attrs.get("resource-id", "")
        self.text = attrs.get("text", "")
        self.desc = attrs.get("content-desc", "")
        self.cls = attrs.get("class", "")
        left_top, right_bottom = attrs.get("bounds", "[0,0][0,0]")[1:-1].split("][")
        self.left, self.top = (int(v) for v in left_top.split(","))
        self.right, self.bottom = (int(v) for v in right_bottom.split(","))

    @property
    def center(self):
        return (self.left + self.right) // 2, (self.top + self.bottom) // 2

    def __repr__(self):
        return f"<{self.cls} id={self.id} text={self.text!r} [{self.left},{self.top}][{self.right},{self.bottom}]>"


def screen_xml():
    # uiautomator sometimes can't get an idle screen on the first try
    for _ in range(5):
        shell("rm", "-f", "/sdcard/ui.xml", check=False)
        shell("uiautomator", "dump", "/sdcard/ui.xml", check=False)
        raw = adb("exec-out", "cat", "/sdcard/ui.xml", check=False).decode(errors="replace")
        if "</hierarchy>" in raw:
            return raw[raw.find("<?xml"):raw.rfind("</hierarchy>") + len("</hierarchy>")]
        pause(1)
    raise RuntimeError("Couldn't read the screen")


def nodes():
    return [Node(n.attrib) for n in ET.fromstring(screen_xml()).iter("node")]


def find_all(id=None, text=None, contains=None, cls=None, below=0, above=None):
    found = []
    for node in nodes():
        if id and node.id != f"{APP}:id/{id}":
            continue
        if text is not None and node.text != text:
            continue
        if contains and contains.lower() not in (node.text + " " + node.desc).lower():
            continue
        if cls and cls not in node.cls:
            continue
        if node.top < below or (above is not None and node.top >= above):
            continue
        if node.right <= node.left or node.bottom <= node.top:
            continue
        found.append(node)
    return sorted(found, key=lambda n: (n.top, n.left))


def find(**kw):
    found = find_all(**kw)
    return found[0] if found else None


def wait_for(timeout=25, **kw):
    end = time.time() + timeout
    while time.time() < end:
        node = find(**kw)
        if node:
            return node
        pause(1)
    # A freshly booted emulator sometimes puts an "isn't responding" box on top; I press Wait and look once more
    if clear_system_dialog():
        node = find(**kw)
        if node:
            return node
    raise RuntimeError(f"Never saw {kw}. {describe_screen()}")


def clear_system_dialog():
    if find(contains="isn't responding") or find(contains="keeps stopping"):
        button = find(text="Wait") or find(text="Close app") or find(text="OK")
        if button:
            print(f"  dismissed a system dialog with {button.text!r}", flush=True)
            tap(button, wait=3)
            return True
    return False


def describe_screen():
    """What's showing, for the log when a step fails."""
    focus = [line.strip() for line in shell("dumpsys", "window", check=False).splitlines()
             if "mCurrentFocus" in line or "mFocusedApp" in line]
    try:
        texts = [n.text or n.desc for n in nodes() if (n.text or n.desc)]
    except Exception as error:
        texts = [f"(couldn't read the screen: {error})"]
    return f"Focus: {' | '.join(focus[:2])}. On screen: {texts[:25]}"


def on_screen(node):
    # Keep clear of the status bar at the top and the navigation bar at the bottom
    return node.top > 160 and node.bottom < HEIGHT - 200


def swipe(start, end, ms=450):
    shell("input", "swipe", str(WIDTH // 2), str(start), str(WIDTH // 2), str(end), str(ms))
    pause(1)


def scroll_up(share=0.35):
    swipe(int(HEIGHT * 0.70), int(HEIGHT * (0.70 - share)))


def scroll_down(share=0.35):
    swipe(int(HEIGHT * 0.30), int(HEIGHT * (0.30 + share)))


def to_top(times=6):
    for _ in range(times):
        swipe(int(HEIGHT * 0.25), int(HEIGHT * 0.85), 250)


def scroll_to(tries=10, **kw):
    """Scrolls down the page until the thing is fully on screen."""
    for _ in range(tries):
        node = find(**kw)
        if node and on_screen(node):
            return node
        if node and node.top <= 160:
            scroll_down(0.2)
        else:
            scroll_up(0.3)
    raise RuntimeError(f"Couldn't scroll to {kw}")


# ---------- acting ----------

def tap(target, wait=1.2):
    x, y = target.center if isinstance(target, Node) else target
    shell("input", "tap", str(x), str(y))
    pause(wait)


def tap_on(wait=1.2, **kw):
    tap(scroll_to(**kw), wait)


def type_text(value):
    shell("input", "text", value.replace(" ", "%s"))
    pause(0.6)


def clear_field():
    shell("input", "keyevent", "KEYCODE_MOVE_END")
    shell("input", "keyevent", *(["KEYCODE_DEL"] * 14))


def keyboard_shown():
    state = shell("dumpsys", "input_method", check=False)
    return any(flag in state for flag in ("mInputShown=true", "isInputViewShown=true", "mIsInputViewShown=true"))


def hide_keyboard():
    if keyboard_shown():
        shell("input", "keyevent", "KEYCODE_BACK")
        pause(0.8)


def back(wait=1.5):
    # Every place that types hides the keyboard right after, so one Back press
    # here is one screen. Checking for the keyboard here sometimes saw an old
    # keyboard state and pressed Back twice, which closed the app.
    shell("input", "keyevent", "KEYCODE_BACK")
    pause(wait)


def back_home():
    """Back to the home screen. If the app closed instead, I open it again so
    the next part still starts from home."""
    back()
    try:
        wait_for(id="greetingText", timeout=8)
        return
    except RuntimeError:
        pass
    if find(id="greetingText") is None:
        print("  not back on the home screen, so I'm opening the app again", flush=True)
        open_home()


def fill(field, value):
    tap(field, 0.6)
    clear_field()
    if str(value):
        type_text(str(value))


# ---------- recording ----------

segments = []


def shot(clip, note, wait=1.6):
    """Holds still long enough for the recording to show this step."""
    pause(wait)
    print(f"  {clip}  {note}", flush=True)


def record(title, subtitle, steps):
    """Records the screen while steps() runs, as one captioned part. Android stops
    a recording after three minutes, so a long part is several files in a row."""
    files, done = [], threading.Event()
    part = len(segments)

    def keep_recording():
        while not done.is_set():
            name = f"seg{part:02d}-{len(files):02d}.mp4"
            files.append(name)
            subprocess.run(["adb", "shell", "screenrecord", "--bit-rate", "8000000",
                            "--time-limit", "180", f"/sdcard/{name}"], capture_output=True)

    recorder = threading.Thread(target=keep_recording)
    recorder.start()
    pause(1.5)
    started = time.time()
    try:
        steps()
        pause(1.5)
    finally:
        done.set()
        shell("pkill", "-INT", "screenrecord", check=False)
        recorder.join(timeout=60)
        pause(1)
        for name in files:
            adb("pull", f"/sdcard/{name}", os.path.join(OUT, name), check=False, timeout=240)
        segments.append({"files": files, "title": title, "subtitle": subtitle})
        with open(os.path.join(OUT, "segments.json"), "w", encoding="utf-8") as out:
            json.dump(segments, out, indent=1)
        print(f"  recorded {time.time() - started:.0f}s in {len(files)} file(s)", flush=True)


def save_problem(clip, error):
    problems.append(f"{clip}: {error}")
    folder = os.path.join(OUT, "_problems")
    os.makedirs(folder, exist_ok=True)
    stamp = f"{clip}-{len(problems)}"
    with open(os.path.join(folder, f"{stamp}.png"), "wb") as image:
        image.write(adb("exec-out", "screencap", "-p", check=False))
    with open(os.path.join(folder, f"{stamp}.txt"), "w", encoding="utf-8") as text:
        text.write(traceback.format_exc() + "\n\n")
        try:
            text.write(screen_xml())
        except Exception:
            pass
        # Errors from the emulator's log, which show an app crash if there was one
        text.write("\n\n" + shell("logcat", "-d", "-t", "300", "*:E", check=False))


def open_home():
    """Restarts the app; the login screen sends a signed-in user straight home."""
    hide_keyboard()
    shell("am", "start", "-W", "-S", "-n", f"{APP}/.ui.auth.LoginActivity")
    wait_for(id="greetingText", timeout=40)
    end = time.time() + 60
    while time.time() < end and find(contains="Loading"):
        pause(1)
    pause(2)


# ---------- the demo ----------

today = date.today()
TODAY = today.strftime("%A")


def sign_up():
    clip = "signup"
    wait_for(id="signupLink")
    shot(clip, "Log in screen", wait=2)
    tap(wait_for(id="signupLink"), 2)
    fill(wait_for(id="firstNameInput"), "Alex")
    fill(wait_for(id="lastNameInput"), "Carter")
    hide_keyboard()
    tap_on(id="birthdayButton", wait=1.5)
    tap(wait_for(text="OK"), 1.5)
    fill(scroll_to(id="weightInput"), "154")
    hide_keyboard()
    fill(scroll_to(id="heightInput"), "68")
    hide_keyboard()
    shot(clip, "Filled in")
    tap_on(id="signupButton", wait=3)
    wait_for(id="greetingText", timeout=60)
    shot(clip, "Home with no plan yet", wait=2.5)


def recommend():
    clip = "recommend"
    tap_on(id="recommendButton", wait=2)
    wait_for(id="suggestButton" if find(id="suggestButton") else "goalBar")
    shot(clip, "Goal, focus muscles, split and days", wait=2)
    tap_on(text="Chest", wait=1)
    tap_on(text="Glutes", wait=1)
    tap_on(id="suggestButton", wait=2.5)
    for _ in range(3):
        scroll_up(0.3)
        shot(clip, "Why this plan fits")


def adjust_and_save():
    clip = "save"
    # Put one session on today so there's something to record next
    picker = None
    for _ in range(12):
        picker = find(cls="Spinner", contains="Weekday for")
        if picker and on_screen(picker):
            break
        scroll_up(0.2)
    shot(clip, "The first session")
    if picker and not find(text=TODAY, below=picker.top - 10, above=picker.bottom + 10):
        tap(picker, 1.2)
        option = find(text=TODAY)
        for _ in range(4):
            if option:
                break
            scroll_up(0.2)
            option = find(text=TODAY)
        tap(option, 1.8)
        shot(clip, f"Moved to {TODAY}")
    for _ in range(14):
        node = find(text="Review and save") or find(text="REVIEW AND SAVE")
        if node and on_screen(node):
            break
        swipe(int(HEIGHT * 0.75), int(HEIGHT * 0.30), 600)
    tap(wait_for(contains="Review and save"), 2.5)
    wait_for(id="saveButton")
    shot(clip, "Review the week", wait=2)
    scroll_up(0.4)
    tap(wait_for(id="saveButton"), 2)
    confirm = find(text="Replace") or find(text="REPLACE")
    if confirm:
        tap(confirm, 2)
    wait_for(id="homeButton", timeout=30)
    shot(clip, "Plan saved")
    tap(wait_for(id="homeButton"), 2)
    wait_for(id="greetingText")
    shot(clip, "Home with the plan", wait=2.5)


def record_workout():
    clip = "record"
    to_top()
    tap_on(id="recordButton", wait=2)
    wait_for(id="recordName")
    shot(clip, "A card for each planned exercise", wait=2)
    names = [n.text for n in find_all(id="recordName")][:1]
    done = []
    for sets, reps, weight, stars in ((3, 8, 135, 4), (3, 10, 95, 5), (3, 10, 60, 4)):
        for _ in range(5):
            fresh = [n.text for n in find_all(id="recordName") if n.text not in done]
            if fresh:
                break
            scroll_up(0.2)
        if not fresh:
            break
        name = fresh[0]
        done.append(name)
        record_card(clip, name, sets, reps, weight, stars)
    tap(wait_for(id="saveButton"), 2)
    wait_for(id="greetingText", timeout=30)
    to_top()
    shot(clip, "Today's session with the day total", wait=3)
    scroll_up(0.25)
    shot(clip, "Scrolled")


def seed_history():
    """A few weeks of earlier workouts and weigh-ins, added off camera so the charts have a history."""
    shell("am", "force-stop", APP)
    folder = "files/accounts"
    name = shell("run-as", APP, "ls", folder).split()[0]
    account = json.loads(adb("exec-out", "run-as", APP, "cat", f"{folder}/{name}").decode())
    # The lifts that were just recorded, so each progress line has earlier points
    latest = account["sessions"][-1]["payload"]["exercises"]
    for index, ago in enumerate((27, 23, 20, 16, 13, 9, 6, 2)):
        day = today - timedelta(days=ago)
        stamp = f"{day.isoformat()}T17:00:00.000Z"
        exercises, total = [], 0
        for lift in latest:
            first = lift["sets"][0]
            weight = max(5, round(first["weightLbs"] * (0.80 + 0.025 * index) / 5) * 5)
            sets = [{"set": n + 1, "reps": first["reps"], "weight": weight, "weightLbs": weight}
                    for n in range(len(lift["sets"]))]
            volume = first["reps"] * weight * len(sets)
            total += volume
            exercises.append({"name": lift["name"], "rating": 4, "sets": sets, "totalVolume": volume})
        account["sessions"].append({"id": account["next_session_id"], "logged_at": stamp, "payload": {
            "day": day.strftime("%A"), "date": stamp, "local_date": day.isoformat(),
            "exercises": exercises, "totalVolume": total}})
        account["next_session_id"] += 1
        account["weights"].append({"id": account["next_weight_id"], "weight": round(157.5 - 0.45 * index, 1),
                                   "recorded_on": day.isoformat()})
        account["next_weight_id"] += 1
    local = os.path.join(OUT, "account.json")
    with open(local, "w", encoding="utf-8") as out:
        json.dump(account, out)
    adb("push", local, "/data/local/tmp/account.json")
    shell("run-as", APP, "cp", "/data/local/tmp/account.json", f"{folder}/{name}")
    os.remove(local)
    open_home()


def setup():
    adb("install", "-r", APK, timeout=240)
    # A freshly booted emulator can sit on the lock screen, which hides the app
    shell("input", "keyevent", "KEYCODE_WAKEUP", check=False)
    shell("wm", "dismiss-keyguard", check=False)
    shell("svc", "power", "stayon", "true", check=False)
    shell("settings", "put", "system", "screen_off_timeout", "1800000", check=False)
    # A tidy status bar: fixed clock, full battery, no notification icons
    shell("settings", "put", "global", "sysui_demo_allowed", "1")
    for extra in (["command", "enter"],
                  ["command", "clock", "-e", "hhmm", "0930"],
                  ["command", "battery", "-e", "level", "100", "-e", "plugged", "false"],
                  ["command", "network", "-e", "wifi", "show", "-e", "level", "4"],
                  ["command", "notifications", "-e", "visible", "false"]):
        shell("am", "broadcast", "-a", "com.android.systemui.demo", "-e", *extra, check=False)
    # Typing goes straight to the app, so I turn the keyboard apps off to keep them out of the video
    for ime in shell("ime", "list", "-a", "-s", check=False).split():
        shell("pm", "disable-user", "--user", "0", ime.split("/")[0], check=False)
    # A slow emulator can put "isn't responding" boxes over the app. I hide those,
    # give it a moment to settle and close any that is already up
    shell("settings", "put", "global", "hide_error_dialogs", "1")
    pause(30)
    clear_system_dialog()
    shell("am", "start", "-W", "-n", f"{APP}/.ui.auth.LoginActivity")
    wait_for(id="signupLink", timeout=90)
    pause(4)


def card_field(name, field):
    """A record card's input, found under that card's exercise name."""
    for _ in range(6):
        title = find(id="recordName", text=name)
        if title and on_screen(title):
            nxt = [n for n in find_all(id="recordName") if n.top > title.bottom]
            node = find(id=field, below=title.bottom, above=nxt[0].top if nxt else None)
            if node and on_screen(node):
                return node
        scroll_up(0.2)
    raise RuntimeError(f"Couldn't find {field} for {name}")


def record_card(clip, name, sets, reps, weight, stars, kg=False):
    if kg:
        tap(card_field(name, "unitButton"), 0.8)
    fill(card_field(name, "setsInput"), sets)
    fill(card_field(name, "repsInput"), reps)
    fill(card_field(name, "weightInput"), weight)
    hide_keyboard()
    title = find(id="recordName", text=name)
    nxt = [n for n in find_all(id="recordName") if n.top > title.bottom]
    star_row = find_all(text="★", below=title.bottom, above=nxt[0].top if nxt else None)
    if len(star_row) >= stars:
        tap(sorted(star_row, key=lambda n: n.left)[stars - 1], 0.6)
    shot(clip, f"{name}: {sets} x {reps} at {weight} {'kg' if kg else 'lb'}, {stars} stars")


def demo_progress_and_body():
    clip = "04-progress-body"
    scroll_to(id="progressChart")
    scroll_up(0.15)
    shot(clip, "My progress: top three exercises, last 10 days")
    tap(wait_for(text="30 days", cls="Button"), 1.5)
    shot(clip, "My progress: last 30 days")
    chart = scroll_to(id="progressChart")
    tap((chart.left + int((chart.right - chart.left) * 0.985), chart.center[1]), 1)
    shot(clip, "Tapped today on the chart")
    scroll_to(id="logWeightButton")
    scroll_up(0.2)
    shot(clip, "Body card: weight, trend, goal and BMI")
    fill(wait_for(id="weighInInput"), "154")
    hide_keyboard()
    tap(wait_for(id="logWeightButton"))
    wait_for(contains="Logged", timeout=20)
    shot(clip, "Logged today's weight", wait=2.5)


def demo_volume():
    clip = "05-volume"
    to_top()
    tap(wait_for(id="volumeCard"))
    wait_for(id="totalText")
    shot(clip, "Volume: last 30 days", wait=2.5)
    tap(wait_for(text="7 days", cls="Button"), 2)
    shot(clip, "Volume: last 7 days")
    tap(wait_for(text="90 days", cls="Button"), 2)
    shot(clip, "Volume: last 90 days")
    tap(wait_for(text="30 days", cls="Button"), 2)
    weekly = scroll_to(id="weeklyChart")
    tap((weekly.left + int((weekly.right - weekly.left) * 0.95), weekly.center[1]), 1)
    shot(clip, "Weekly bars: tapped this week")
    daily = scroll_to(id="dailyChart")
    tap((daily.left + int((daily.right - daily.left) * 0.99), daily.center[1]), 1)
    shot(clip, "Daily bars: tapped today")
    tap_on(id="tableToggle")
    scroll_up(0.25)
    shot(clip, "The weekly numbers as a table")
    scroll_to(contains="By body part")
    scroll_up(0.2)
    shot(clip, "By body part")
    scroll_up(0.4)
    shot(clip, "By exercise: best set and estimated one-rep max")
    back_home()


def plate_count(middle):
    for node in find_all():
        if node.text.isdigit() and node.top <= middle <= node.bottom:
            return int(node.text)
    return None


def plus(label, times=1):
    """Adds a plate and checks the count went up, because a tap sometimes misses."""
    for _ in range(times):
        for _attempt in range(4):
            middle = scroll_to(text=label).center[1]
            before = plate_count(middle)
            button = [n for n in find_all(text="+") if n.top <= middle <= n.bottom]
            if button:
                tap(button[0], 0.8)
            if plate_count(middle) != before:
                break


def demo_plates():
    clip = "06-plates"
    tap_on(id="plateButton")
    wait_for(id="totalText")
    shot(clip, "Plate calculator: empty bar")
    plus("45 lb")
    shot(clip, "Added a 45")
    plus("45 lb")
    shot(clip, "Added another 45")
    plus("25 lb")
    plus("10 lb")
    shot(clip, "Added a 25 and a 10")
    to_top()
    tap(wait_for(id="kgButton"), 1.5)
    shot(clip, "Kilograms")
    plus("20 kg", 2)
    plus("10 kg")
    to_top()
    shot(clip, "Two 20s and a 10 in kg")
    back_home()


def demo_library():
    clip = "07-library"
    to_top()
    tap(wait_for(id="libraryButton"))
    wait_for(id="grid")
    shot(clip, "Exercise library with photos", wait=5)
    # Chips report themselves as radio buttons, and the grid's tags read "Chest, Barbell", so the exact text is enough
    tap(wait_for(text="Chest"), 3)
    shot(clip, "Filtered to chest")
    tap(wait_for(id="equipmentSpinner"), 1)
    tap(wait_for(text="Dumbbell"), 3)
    shot(clip, "Chest and dumbbell")
    tap(wait_for(id="levelSpinner"), 1)
    tap(wait_for(text="Beginner"), 3)
    shot(clip, "Chest, dumbbell, beginner")
    tap(wait_for(id="clearFiltersButton"), 1.5)
    fill(wait_for(id="searchInput"), "squat")
    hide_keyboard()
    shot(clip, "Searched for squat", wait=4)
    tap_on(text="Barbell Squat", wait=1)
    wait_for(id="titleText")
    shot(clip, "Exercise page: start and finish photos", wait=5)
    scroll_up(0.4)
    shot(clip, "Exercise page: tutorial videos")
    scroll_up(0.45)
    shot(clip, "Exercise page: step by step")
    scroll_up(0.45)
    shot(clip, "Exercise page: form pointers and muscles")
    back()
    back_home()


def demo_theme():
    clip = "08-theme"
    to_top()
    tap(wait_for(id="settingsButton"))
    tap_on(id="themeButton", wait=3)
    shot(clip, "Settings in the dark theme")
    back(3)
    wait_for(id="greetingText")
    shot(clip, "Home in the dark theme", wait=2)
    scroll_to(id="progressChart")
    scroll_up(0.15)
    shot(clip, "Progress and Body in the dark theme")


def main():
    os.makedirs(OUT, exist_ok=True)
    print(f"Today is {TODAY}", flush=True)
    try:
        setup()
    except Exception as error:
        save_problem("setup", error)
        with open(os.path.join(OUT, "problems.txt"), "w", encoding="utf-8") as summary:
            summary.write("\n".join(problems))
        raise
    parts = (
        (sign_up, "Create an account", "A few details. Everything stays on your phone."),
        (recommend, "Recommend a workout", "Pick a goal and focus muscles, and see why the plan fits."),
        (adjust_and_save, "Adjust it, then save", "Move days around, review the week and save."),
        (record_workout, "Record a workout", "A card for each planned exercise, with the day's total."),
        (None, None, None),
        (demo_progress_and_body, "Track your progress", "Top lifts over time, and your body weight."),
        (demo_volume, "Training volume", "Weekly and daily totals, by body part and exercise."),
        (demo_plates, "Plate calculator", "See what goes on the bar, in pounds or kilograms."),
        (demo_library, "Exercise library", "Search and filter, with photos, steps and tutorials."),
        (demo_theme, "Light and dark themes", "One tap in Settings."),
    )
    for part, title, subtitle in parts:
        step = part or seed_history
        print(step.__name__, flush=True)
        try:
            record(title, subtitle, part) if part else step()
        except Exception as error:
            print(f"  problem: {error}", flush=True)
            save_problem(step.__name__, error)
            # Without an account there's nothing to show, so I stop here
            if step is sign_up:
                with open(os.path.join(OUT, "problems.txt"), "w", encoding="utf-8") as summary:
                    summary.write("\n".join(problems))
                raise
            try:
                open_home()
            except Exception as again:
                save_problem("open_home", again)
    with open(os.path.join(OUT, "problems.txt"), "w", encoding="utf-8") as summary:
        summary.write("\n".join(problems) or "none")
    print(f"Done with {len(problems)} problem(s)", flush=True)


if __name__ == "__main__":
    main()
