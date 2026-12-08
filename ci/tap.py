"""Znajduje element ekranu po tekście (regex) przez uiautomator i stuka w jego środek."""
import re, subprocess, sys, time

def dump():
    subprocess.run(["adb", "shell", "uiautomator", "dump", "/sdcard/ui.xml"], capture_output=True)
    return subprocess.run(["adb", "shell", "cat", "/sdcard/ui.xml"], capture_output=True, text=True).stdout

pat = re.compile(sys.argv[1], re.I)
for attempt in range(3):
    xml = dump()
    for m in re.finditer(r'<node [^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml):
        text, x1, y1, x2, y2 = m.group(1), *map(int, m.groups()[1:])
        if pat.search(text):
            x, y = (x1 + x2) // 2, (y1 + y2) // 2
            print(f"tap '{text}' at {x},{y}")
            subprocess.run(["adb", "shell", "input", "tap", str(x), str(y)])
            sys.exit(0)
    time.sleep(1)
print("NOT FOUND:", sys.argv[1])
sys.exit(1)
