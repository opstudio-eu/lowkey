#!/usr/bin/env python3
"""Run Lowkey's accessibility regression probes on an isolated Android emulator."""

import argparse
import hashlib
import re
import shlex
import subprocess
from datetime import datetime, timezone
from pathlib import Path

APP = "com.rheerkens.androidkeyboard.uipreview"
TEST_APP = APP + ".test"
IME = APP + "/com.rheerkens.androidkeyboard.ime.SlimKeyboardService"
RUNNER = TEST_APP + "/com.rheerkens.androidkeyboard.test.KeyboardTouchProbe"
PROBES = (
    "key-event-passthrough", "autocomplete-undo", "annotation-controls", "cursor-buttons",
    "clipboard-actions", "backup", "placement-buttons", "dictation-recovery",
    "dictation-restart", "last-message", "clipboard-shortcut", "dictation-shortcut",
    "text-review", "focus-return",
)
ROOT = Path(__file__).resolve().parents[1]


def probe_passed(probe, exit_code, output):
    return (
        exit_code == 0
        and re.search(rf"(?m)^(?:INSTRUMENTATION_RESULT: stream=)?probe={re.escape(probe)} PASS:", output) is not None
        and re.findall(r"(?m)^INSTRUMENTATION_CODE: ([+-]?\d+)\s*$", output) == ["0"]
        and not re.search(r"(?mi)^(?:INSTRUMENTATION_(?:FAILED|ABORTED):|(?:INSTRUMENTATION_RESULT: stream=)?FAIL:|(?:INSTRUMENTATION_RESULT: )?shortMsg=)", output)
    )


def utc():
    return datetime.now(timezone.utc).isoformat(timespec="seconds")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="dedicated emulator serial (emulator-N)")
    parser.add_argument("--adb", default="adb", help="adb executable, local or on the SSH host")
    parser.add_argument("--ssh-host", help="optional SSH config alias for remote adb")
    parser.add_argument("--app-apk", type=Path, default=ROOT / "app/build/outputs/apk/debug/app-debug.apk")
    parser.add_argument("--test-apk", type=Path, default=ROOT / "app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk")
    parser.add_argument("--probe", action="append", choices=PROBES, help="run selected probes instead of the full suite")
    args = parser.parse_args()
    if not re.fullmatch(r"emulator-\d+", args.serial):
        parser.error("only an isolated emulator is supported")
    if args.ssh_host and not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9._-]*", args.ssh_host):
        parser.error("--ssh-host must be an SSH config alias")

    output_dir = ROOT / "build/wcag-aa" / datetime.now(timezone.utc).strftime("probes-%Y%m%dT%H%M%S-%fZ")
    output_dir.mkdir(parents=True, exist_ok=False)
    print(f"Evidence: {output_dir}", flush=True)

    def adb(*arguments, timeout=20):
        command = [args.adb, "-s", args.serial, *arguments]
        if args.ssh_host:
            command = ["ssh", "-o", "BatchMode=yes", "-o", "ConnectTimeout=8", args.ssh_host, shlex.join(command)]
        return subprocess.run(command, timeout=timeout, text=True, encoding="utf-8", errors="replace",
                              stdout=subprocess.PIPE, stderr=subprocess.STDOUT, check=False)

    def read(*arguments):
        result = adb(*arguments)
        if result.returncode:
            raise RuntimeError(f"adb {arguments[0]} exited {result.returncode}: {result.stdout.strip()}")
        return result.stdout.strip()

    def hashes():
        verified = {}
        for package, apk in ((APP, args.app_apk), (TEST_APP, args.test_apk)):
            with apk.open("rb") as stream:
                local = hashlib.file_digest(stream, "sha256").hexdigest()
            paths = re.findall(r"(?m)^package:(/[^\s]+\.apk)\s*$", read("shell", "pm", "path", package))
            if len(paths) != 1 or not re.fullmatch(r"/[A-Za-z0-9_./~+=-]+\.apk", paths[0]):
                raise RuntimeError(f"Expected a single installed APK for {package}")
            installed = re.search(r"(?m)^([a-fA-F0-9]{64})\s", read("shell", "sha256sum", paths[0]))
            if not installed or installed[1].lower() != local:
                raise RuntimeError(f"Local and installed APK SHA-256 differ for {package}")
            verified[package] = local
        return verified

    def write(name, content):
        (output_dir / name).write_text(content, encoding="utf-8")

    try:
        candidate = hashes()
        def property_value(*arguments):
            return read("shell", *arguments).rpartition("\n")[2]

        selected = property_value("settings", "get", "secure", "default_input_method")
        if selected not in (IME, APP + "/.ime.SlimKeyboardService"):
            raise RuntimeError("Select Lowkey UI Preview as the emulator's keyboard and close its device session before running")
        version = property_value("getprop", "ro.build.version.release")
        sdk = property_value("getprop", "ro.build.version.sdk")
        if not version or not sdk.isdecimal():
            raise RuntimeError("Couldn't determine the emulator's Android version/API")
        locale = property_value("settings", "get", "system", "system_locales")
        if locale in ("", "null"):
            locale = property_value("getprop", "persist.sys.locale") or property_value("getprop", "ro.product.locale")
        app_locale = ""
        if int(sdk) >= 33:
            locales = re.search(r"are \[([^\]]*)\]\s*$", read("shell", "cmd", "locale", "get-app-locales", APP))
            if not locales:
                raise RuntimeError("Couldn't determine the preview app language")
            app_locale = locales[1].strip()
        if not re.match(r"^en(?:[-_,]|$)", locale) or (app_locale and not re.match(r"^en(?:[-_,]|$)", app_locale)) or not locale:
            raise RuntimeError(f"Set Android and the preview app to English (system: {locale}, app: {app_locale or 'system'})")
        services = property_value("settings", "get", "secure", "enabled_accessibility_services")
        if services not in ("", "null"):
            raise RuntimeError("Disable accessibility services for instrumentation; run TalkBack and Switch Access separately")
        font_scale = property_value("settings", "get", "system", "font_scale")
        screen = read("shell", "wm", "size") + "\n" + read("shell", "wm", "density")
    except (OSError, RuntimeError, subprocess.TimeoutExpired) as error:
        write("summary.txt", f"BLOCKED: {error}\n")
        print(f"BLOCKED: {error}")
        return 2

    header = (
        f"Android {version} (API {sdk}); locale: {locale}; preview: {app_locale or 'system'}; font scale: {font_scale}\n"
        f"{screen}\nIME: {selected}; accessibility services: off\n"
        + "".join(f"{package}: {digest}\n" for package, digest in candidate.items())
    )
    summary = []
    probes = list(dict.fromkeys(args.probe or PROBES))
    for index, probe in enumerate(probes):
        start = utc()
        try:
            result = adb("shell", "am", "instrument", "-w", "-r", "-e", "probe", probe, RUNNER, timeout=120)
            state = "PASS" if probe_passed(probe, result.returncode, result.stdout) else "FAIL"
            details = f"adb exit: {result.returncode}\n{result.stdout}"
        except (OSError, subprocess.TimeoutExpired) as error:
            state, details = "BLOCKED", str(error)
        line = f"{probe}: {state}"
        write(probe + ".txt", f"{header}Start: {start}\nEnd: {utc()}\n{line}\n{details}\n")
        print(line, flush=True)
        summary.append(line)
        if state == "BLOCKED":
            # A timed-out process may still be using UiAutomation on the emulator.
            summary.extend(f"{pending}: NOT RUN" for pending in probes[index + 1:])
            break

    try:
        if hashes() != candidate:
            raise RuntimeError("The APK pair changed while the suite ran")
    except (OSError, RuntimeError, subprocess.TimeoutExpired) as error:
        summary.append(f"Run invalidated — BLOCKED: {error}")
        print(summary[-1], flush=True)
    write("summary.txt", header + "\n".join(summary) + f"\nEnd: {utc()}\n")
    if any("BLOCKED" in line for line in summary):
        return 2
    return int(any(line.endswith(": FAIL") for line in summary))


if __name__ == "__main__":
    raise SystemExit(main())
