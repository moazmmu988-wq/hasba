#!/usr/bin/env python3
"""Drives the Hasba calculator on a real emulator with real taps and checks exact digits."""
import subprocess, sys, time, re, os, hashlib, math, xml.etree.ElementTree as ET

sys.set_int_max_str_digits(2000000)

PKG = "com.moaz.hasba"
TAG = "Hasba"
SCREENS = "screens"
os.makedirs(SCREENS, exist_ok=True)

coords = {}
RESULT_MARK = [0]


def sh(*args, timeout=180):
    return subprocess.run(args, capture_output=True, text=True, timeout=timeout)


def adb(*args, timeout=180):
    return sh("adb", *args, timeout=timeout)


def fail(msg):
    print("FAIL:", msg, flush=True)
    raise SystemExit(1)


def nodes():
    for _ in range(6):
        r = adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        if "dumped" in (r.stdout + r.stderr):
            break
        time.sleep(0.6)
    adb("pull", "/sdcard/ui.xml", "/tmp/ui.xml")
    try:
        root = ET.parse("/tmp/ui.xml").getroot()
    except Exception as e:
        fail("could not parse ui dump: %s" % e)
    return list(root.iter("node"))


def center(n):
    m = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", n.get("bounds"))
    x1, y1, x2, y2 = map(int, m.groups())
    return (x1 + x2) // 2, (y1 + y2) // 2


def find_desc(desc, tries=12):
    for _ in range(tries):
        for n in nodes():
            if n.get("content-desc") == desc:
                return n
        time.sleep(0.4)
    return None


def tap(desc, fresh=False):
    if fresh or desc not in coords:
        n = find_desc(desc)
        if n is None:
            fail("key not on screen: " + desc)
        coords[desc] = center(n)
    x, y = coords[desc]
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(0.22)


def invalidate():
    coords.clear()


DIGITS = {str(d): "k:" + str(d) for d in range(10)}
DIGITS["."] = "k:dot"


def type_keys(s):
    for ch in s:
        tap(DIGITS[ch])


def screenshot(name):
    p = os.path.join(SCREENS, name)
    r = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=120)
    with open(p, "wb") as f:
        f.write(r.stdout)
    print("shot", p, len(r.stdout), flush=True)


def logs():
    r = adb("logcat", "-d", "-s", TAG + ":I")
    return [l for l in r.stdout.splitlines() if TAG in l]


def mark():
    return len(logs())


def wait_line(key, since, timeout=60):
    t0 = time.time()
    while time.time() - t0 < timeout:
        ls = logs()
        for l in ls[since:]:
            if key in l:
                return l
        time.sleep(0.4)
    fail("timeout waiting for %s in logcat" % key)


def field(line, name):
    m = re.search(name + r"=(\S+)", line)
    return m.group(1) if m else None


def sha256(s):
    return hashlib.sha256(s.encode()).hexdigest()


def expect_result(label, expected_plain, max_ms=None, expect_approx=None):
    line = wait_line("RESULT", RESULT_MARK[0])
    RESULT_MARK[0] = mark()
    got_sha = field(line, "sha")
    got_digits = int(field(line, "digits"))
    got_ms = int(field(line, "ms"))
    got_approx = field(line, "approx")
    want_digits = len([c for c in expected_plain if c.isdigit()])
    print("%-16s sha=%s digits=%d ms=%d approx=%s head=%s tail=%s"
          % (label, got_sha[:12], got_digits, got_ms, got_approx, field(line, "head"), field(line, "tail")), flush=True)
    if got_sha != sha256(expected_plain):
        fail("%s: wrong digits (want %d digits starting %s)" % (label, want_digits, expected_plain[:24]))
    if got_digits != want_digits:
        fail("%s: digit count %d != %d" % (label, got_digits, want_digits))
    if max_ms is not None and got_ms > max_ms:
        fail("%s: took %d ms, limit %d ms" % (label, got_ms, max_ms))
    if expect_approx is not None and got_approx != expect_approx:
        fail("%s: approx flag %s, expected %s" % (label, got_approx, expect_approx))
    return got_ms


def calc(expr_keys, eq=True):
    """Clear, tap the given key sequence, optionally press =."""
    tap("k:clear")
    for k in expr_keys:
        tap(k)
    if eq:
        tap("k:eq")


def main():
    print("waiting for device", flush=True)
    adb("wait-for-device")
    r = adb("install", "-r", "out/hasba.apk")
    print(r.stdout, r.stderr, flush=True)
    if "Success" not in r.stdout:
        fail("apk install failed")

    adb("shell", "settings", "put", "global", "window_animation_scale", "0")
    adb("shell", "settings", "put", "global", "transition_animation_scale", "0")
    adb("shell", "settings", "put", "global", "animator_duration_scale", "0")
    adb("shell", "am", "force-stop", PKG)
    adb("logcat", "-c")
    adb("shell", "am", "start", "-n", PKG + "/.MainActivity")
    time.sleep(6)
    screenshot("01-open.png")

    # ---- 100! ----
    RESULT_MARK[0] = mark()
    calc(["k:1", "k:0", "k:0", "k:fact"])
    expect_result("100!", str(math.factorial(100)))
    screenshot("02-factorial-100.png")

    # ---- 2^1000 ----
    RESULT_MARK[0] = mark()
    calc(["k:2", "k:pow", "k:1", "k:0", "k:0", "k:0"])
    expect_result("2^1000", str(2 ** 1000))

    # ---- 99999999999^7 ----
    RESULT_MARK[0] = mark()
    calc(["k:9", "k:9", "k:9", "k:9", "k:9", "k:9", "k:9", "k:9", "k:9", "k:9", "k:9", "k:pow", "k:7"])
    expect_result("99999999999^7", str(99999999999 ** 7))
    screenshot("03-eleven-nines.png")

    # ---- 10000! under 3 s ----
    RESULT_MARK[0] = mark()
    calc(["k:1", "k:0", "k:0", "k:0", "k:0", "k:fact"])
    expect_result("10000!", str(math.factorial(10000)), max_ms=3000)
    screenshot("04-factorial-10000.png")

    # ---- 2^100000 under 3 s ----
    RESULT_MARK[0] = mark()
    calc(["k:2", "k:pow", "k:1", "k:0", "k:0", "k:0", "k:0", "k:0"])
    expect_result("2^100000", str(2 ** 100000), max_ms=3000)
    screenshot("05-two-to-100000.png")

    # ---- copy the exact digits ----
    RESULT_MARK[0] = mark()
    tap("k:copy")
    line = wait_line("COPY", RESULT_MARK[0])
    RESULT_MARK[0] = mark()
    if field(line, "sha") != sha256(str(2 ** 100000)):
        fail("copy: clipboard text is not the exact digits")
    print("copy ok", flush=True)
    screenshot("06-copy.png")

    # ---- history ----
    RESULT_MARK[0] = mark()
    tap("k:hist", fresh=True)
    line = wait_line("HISTOPEN", RESULT_MARK[0])
    n_hist = int(field(line, "n"))
    if n_hist < 5:
        fail("history only has %d entries" % n_hist)
    time.sleep(1.0)
    screenshot("07-history.png")
    RESULT_MARK[0] = mark()
    tap("k:histitem0", fresh=True)
    line = wait_line("HISTREUSE", RESULT_MARK[0])
    reused_sha = field(line, "value_sha")
    RESULT_MARK[0] = mark()
    tap("k:eq")
    line = wait_line("RESULT", RESULT_MARK[0])
    RESULT_MARK[0] = mark()
    if field(line, "sha") != reused_sha:
        fail("history reuse did not produce the stored value")
    print("history reuse ok", reused_sha[:12], flush=True)

    # ---- division: 50 digits, approximate ----
    RESULT_MARK[0] = mark()
    calc(["k:1", "k:div", "k:3"])
    expect_result("1/3", "0." + "3" * 50, expect_approx="1")
    screenshot("08-one-third.png")

    # ---- DEG trig ----
    RESULT_MARK[0] = mark()
    calc(["k:3", "k:0", "k:sin"])
    expect_result("sin(30) deg", "0.5")
    screenshot("09-sin-30-deg.png")

    # ---- inverse trig, same pad ----
    RESULT_MARK[0] = mark()
    calc(["k:0", "k:dot", "k:5", "k:asin"])
    expect_result("asin(0.5) deg", "30")
    screenshot("10-asin-half.png")

    # ---- second pad ----
    tap("k:tab2", fresh=True)
    invalidate()
    time.sleep(0.8)
    screenshot("11-scientific-pad.png")
    RESULT_MARK[0] = mark()
    tap("k:clear2")
    tap("k:7b")
    tap("k:mod2")
    tap("k:4b")
    tap("k:eq")
    expect_result("7 mod 4", "3")
    tap("k:tab1", fresh=True)
    invalidate()
    time.sleep(0.5)

    # ---- RAD toggle ----
    tap("k:deg", fresh=True)
    invalidate()
    wait_line("DEG 0", 0)
    RESULT_MARK[0] = mark()
    calc(["k:3", "k:0", "k:sin"])
    line = wait_line("RESULT", RESULT_MARK[0])
    RESULT_MARK[0] = mark()
    head = field(line, "head")
    if not head.startswith("-0.98803162409286"):
        fail("sin(30) in RAD gave %s" % head)
    print("radians ok", head, flush=True)
    screenshot("12-sin-30-rad.png")

    # ---- error handling ----
    RESULT_MARK[0] = mark()
    calc(["k:1", "k:div", "k:0"])
    line = wait_line("ERROR", RESULT_MARK[0])
    RESULT_MARK[0] = mark()
    print("error line:", line[-70:], flush=True)
    screenshot("13-divide-by-zero.png")

    # ---- memory ----
    RESULT_MARK[0] = mark()
    tap("k:mc")
    tap("k:clear")
    type_keys("5")
    tap("k:mplus")
    tap("k:clear")
    tap("k:mr")
    tap("k:eq")
    expect_result("memory 5", "5")
    screenshot("14-memory.png")

    # ---- persistence across a cold start ----
    adb("shell", "am", "force-stop", PKG)
    time.sleep(2)
    adb("logcat", "-c")
    adb("shell", "am", "start", "-n", PKG + "/.MainActivity")
    time.sleep(6)
    line = wait_line("OPEN", 0)
    if field(line, "ans_sha") != sha256("5"):
        fail("ans did not survive the restart: %s" % line)
    h = int(field(line, "hist"))
    if h < 6:
        fail("history did not survive the restart: %d entries" % h)
    print("persistence ok: hist=%d" % h, flush=True)
    screenshot("15-reopened.png")

    # ---- crashes ----
    r = adb("logcat", "-d")
    crashes = r.stdout.count("FATAL EXCEPTION")
    print("CRASHES=%d" % crashes, flush=True)
    if crashes != 0:
        fail("crash found in logcat")

    print("ALL CHECKS PASSED", flush=True)


if __name__ == "__main__":
    try:
        main()
    except SystemExit:
        raise
    except Exception:
        import traceback
        traceback.print_exc()
        sys.exit(1)
