import unittest
from package_assets import check_runner

STANDARD = """  E: manifest (line=2)
    A: package="org.saath.app.test"
      E: instrumentation (line=9)
        A: http://schemas.android.com/apk/res/android:name(0x01010003)="org.saath.app.OfflineBenchmark"
        A: http://schemas.android.com/apk/res/android:targetPackage(0x01010021)="org.saath.app"
"""
LAB = STANDARD.replace('app.test','app.lab.test').replace('app"', 'app.lab"')


class RunnerTest(unittest.TestCase):
    def test_variants(self):
        check_runner(STANDARD)
        check_runner(LAB, lab=True)
        with self.assertRaises(ValueError):
            check_runner(STANDARD, lab=True)

    def test_reject_mismatches(self):
        for data in ('', LAB, STANDARD*2, STANDARD.replace('app.test','app.system.test'),
                     STANDARD.replace('OfflineBenchmark','SystemTest'),
                     STANDARD.replace('instrumentation','application'),
                     STANDARD.replace('targetPackage','somethingElse'),
                     STANDARD+'      E: instrumentation (line=10)',
                     STANDARD.replace('        A:', '      E: application\n        A:')):
            with self.subTest(data=data), self.assertRaises(ValueError):
                check_runner(data)
