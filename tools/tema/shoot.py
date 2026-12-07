#!/usr/bin/env python3
"""Drive the TEMA app on an emulator with adb and save screenshots + UI dumps to out/."""
import os
import re
import subprocess
import sys
import time

PKG = sys.argv[1]
OUT = "out"
os.makedirs(OUT, exist_ok=True)


def adb(*args, binary=False):
    r = subprocess.run(["adb", *args], capture_output=True)
    return r.stdout if binary else r.stdout.decode(errors="replace")


def shot(name):
    with open(f"{OUT}/{name}.png", "wb") as f:
        f.write(adb("exec-out", "screencap", "-p", binary=True))
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    xml = adb("shell", "cat", "/sdcard/ui.xml")
    with open(f"{OUT}/{name}.xml", "w") as f:
        f.write(xml)
    texts = [t for t in re.findall(r'text="([^"]*)"', xml) if t]
    print(name, "->", texts)
    return xml


def tap(xml, labels):
    for node in re.finditer(r"<node [^>]*>", xml):
        n = node.group(0)
        t = re.search(r'text="([^"]*)"', n)
        if t and t.group(1) in labels:
            b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
            x = (int(b.group(1)) + int(b.group(3))) // 2
            y = (int(b.group(2)) + int(b.group(4))) // 2
            print("tap", t.group(1), x, y)
            adb("shell", "input", "tap", str(x), str(y))
            return True
    print("not found", labels)
    return False


adb("shell", "cmd", "locale", "set-app-locales", PKG, "--locales", "ru-RU")
adb("shell", "input", "keyevent", "KEYCODE_HOME")
time.sleep(3)
adb("shell", "input", "swipe", "540", "2000", "540", "600", "300")
time.sleep(3)
shot("00-apps")
adb("shell", "input", "keyevent", "KEYCODE_HOME")
time.sleep(2)
adb("shell", "monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1")
time.sleep(25)
xml = shot("01-welcome")
if tap(xml, ["Войти", "Sign in manually", "Продолжить", "Continue"]):
    time.sleep(10)
    xml = shot("02-server")
    if tap(xml, ["Продолжить", "Continue"]):
        time.sleep(12)
        shot("03-login")
