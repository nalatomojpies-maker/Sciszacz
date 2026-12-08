"""Znajduje element ekranu po tekście (regex) przez uiautomator i stuka w jego środek."""
import re, subprocess, sys, time

def dump():
    subprocess.run(["adb", "shell", "uiautomator", "dump", "/sdcard/ui.xml"], capture_output=True)
    return subprocess.run(["adb", "shell", "cat", "/sdcard/ui.xml"], capture_output=True, text=True).stdout

pat = re.compile(sys.argv[1], re.I)
import os
nth = int(os.environ.get('NTH', '1'))
for attempt in range(int(os.environ.get('TRIES', '3'))):
    xml = dump()
    for node in re.finditer(r'<node [^>]*>', xml):
        n = node.group(0)
        t = re.search(r' text="([^"]*)"', n); cd = re.search(r'content-desc="([^"]*)"', n)
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if not b: continue
        text = (t.group(1) if t else "") or (cd.group(1) if cd else "")
        x1, y1, x2, y2 = map(int, b.groups())
        if pat.search(text):
            nth -= 1
            if nth > 0: continue
            x, y = (x1 + x2) // 2, (y1 + y2) // 2
            print(f"tap '{text}' at {x},{y}")
            subprocess.run(["adb", "shell", "input", "tap", str(x), str(y)])
            sys.exit(0)
    time.sleep(1)
print("NOT FOUND:", sys.argv[1])
sys.exit(1)
