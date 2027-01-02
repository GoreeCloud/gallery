"""Proves that check_apk.py refuses an app that could go online or opens a new door."""
import unittest

from check_apk import P, PACKAGE, problems

A = "A: http://schemas.android.com/apk/res/android:"


def manifest(extra: str = "", clear: str = "false", widgets: int = 3) -> str:
    return f'''E: manifest (line=2)
  A: package="{PACKAGE}" (Raw: "{PACKAGE}")
    E: uses-permission (line=5)
      {A}name(0x01010003)="{P}READ_MEDIA_IMAGES" (Raw: "x")
{extra}
    E: application (line=9)
      {A}usesCleartextTraffic(0x010104ec)={clear}
        E: activity (line=20)
          {A}name(0x01010003)="{PACKAGE}.MainActivity" (Raw: "x")
          {A}exported(0x01010010)=true
''' + f'''        E: receiver (line=30)
          {A}name(0x01010003)="{PACKAGE}.DayWidget" (Raw: "x")
          {A}exported(0x01010010)=false
            E: meta-data (line=33)
              {A}name(0x01010003)="android.appwidget.provider" (Raw: "x")
''' * widgets


class CheckApk(unittest.TestCase):
    def test_good(self):
        self.assertEqual(problems(manifest()), [])

    def test_network_permissions(self):
        for name in ("INTERNET", "ACCESS_NETWORK_STATE", "ACCESS_WIFI_STATE", "ACCESS_MEDIA_LOCATION", "MANAGE_EXTERNAL_STORAGE"):
            for tag in ("uses-permission", "uses-permission-sdk-23"):
                bad = manifest(f'    E: {tag} (line=6)\n      {A}name(0x01010003)="{P}{name}" (Raw: "x")')
                self.assertEqual(problems(bad), [f"Permission that Gallery must not have: {P}{name}"])

    def test_open_door(self):
        bad = manifest() + f'        E: service (line=30)\n          {A}name(0x01010003)="x.Y" (Raw: "x")\n          {A}exported(0x01010010)=true\n'
        self.assertEqual(problems(bad), ["Other apps can open x.Y"])

    def test_widgets(self):
        self.assertEqual(problems(manifest(widgets=8)), [])
        for number in (0, 9):
            self.assertEqual(problems(manifest(widgets=number)), [f"An app has one to eight widgets, not {number}"])

    def test_other_rules(self):
        self.assertIn("Plain web traffic is not switched off", problems(manifest(clear="true")))
        self.assertIn("Gallery must not look for other apps", problems(manifest("    E: queries (line=7)")))
        self.assertIn("This is not Gallery", problems(""))


if __name__ == "__main__":
    unittest.main()
