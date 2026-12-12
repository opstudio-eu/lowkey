#!/usr/bin/env python3
"""Exercise the acceptance rules without an Android device."""

import runpy
import unittest
from pathlib import Path

runner = runpy.run_path(str(Path(__file__).with_name("wcag-probes.py")))
passed = runner["probe_passed"]


class ProbeResultTest(unittest.TestCase):
    def test_requires_exact_probe_success_and_final_code(self):
        good = "INSTRUMENTATION_RESULT: stream=probe=backup PASS: verified\r\nINSTRUMENTATION_CODE: 0\r\n"
        self.assertTrue(passed("backup", 0, good))
        self.assertFalse(passed("backup", 1, good))
        self.assertFalse(passed("clipboard-actions", 0, good))
        self.assertFalse(passed("backup", 0, good.replace("CODE: 0", "CODE: 1")))
        self.assertFalse(passed("backup", 0, good.split("INSTRUMENTATION_CODE")[0]))
        self.assertFalse(passed("backup", 0, good.replace("PASS:", "PASSED:")))

    def test_failure_markers_win_even_on_zero_exit(self):
        good = "INSTRUMENTATION_RESULT: stream=probe=backup PASS: verified\nINSTRUMENTATION_CODE: 0\n"
        for marker in ("FAIL: AssertionError", "INSTRUMENTATION_FAILED: runner crashed", "shortMsg=Process crashed"):
            with self.subTest(marker=marker):
                self.assertFalse(passed("backup", 0, good + marker))


if __name__ == "__main__":
    unittest.main()
