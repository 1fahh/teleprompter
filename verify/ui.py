"""Drive the app on a running emulator/device by accessibility labels instead of coordinates.

Usage: python3 verify/ui.py tap "Gravar"        tap the node whose content-desc or text matches (exact, then substring)
       python3 verify/ui.py find "Gravar"       print the node's bounds or exit 1
       python3 verify/ui.py dump                print every labelled node with its bounds
"""
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

ADB = ["adb"]


def hierarchy():
    subprocess.run(ADB + ["shell", "uiautomator", "dump", "/sdcard/ui.xml"], check=True, capture_output=True)
    xml = subprocess.run(ADB + ["exec-out", "cat", "/sdcard/ui.xml"], check=True, capture_output=True).stdout
    return ET.fromstring(xml)


def labelled(root):
    for node in root.iter("node"):
        label = node.get("content-desc") or node.get("text") or ""
        if label:
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
            yield label, (x1, y1, x2, y2)


def find(label):
    nodes = list(labelled(hierarchy()))
    for wanted in (lambda l: l == label, lambda l: label.lower() in l.lower()):
        for l, b in nodes:
            if wanted(l):
                return l, b
    return None


def main():
    cmd = sys.argv[1]
    if cmd == "dump":
        for l, b in labelled(hierarchy()):
            print(f"{b}\t{l}")
        return
    hit = find(sys.argv[2])
    if not hit:
        print(f"not found: {sys.argv[2]}", file=sys.stderr)
        sys.exit(1)
    l, (x1, y1, x2, y2) = hit
    if cmd == "find":
        print(f"{(x1, y1, x2, y2)}\t{l}")
    elif cmd == "tap":
        subprocess.run(ADB + ["shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2)], check=True)
        print(f"tapped {l}")


if __name__ == "__main__":
    main()
