import unittest
from contextlib import redirect_stdout
from io import StringIO
from pathlib import Path
from tempfile import TemporaryDirectory
from validate import evaluate, metrics


class AgreementTest(unittest.TestCase):
    def test_perfect_agreement(self):
        self.assertEqual((1, 0, 1), metrics([(0, 0), (1, 1), (2, 2), (3, 3)]))

    def test_opposite_and_severe_errors(self):
        self.assertEqual((-1, 1, 1), metrics([(3, 0), (0, 3)]))

    def test_export_and_independent_judgment(self):
        with TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "forecast.csv").write_text(
                "download_utc,hour_utc,v2,wind_only,version\n"
                "2026-12-29T08:00Z,2026-12-29T09:00Z,YELLOW,GREEN,1.4.0\n")
            path = root / "observations.csv"
            path.write_text(
                "file,hour_utc,site,season,split,judgment,observed_wind_kn,observed_gust_kn,observed_wave_m\n"
                "forecast.csv,2026-12-29T10:00+01:00,A,winter,test,RED,,,\n")
            report = StringIO()
            with redirect_stdout(report):
                evaluate(path)
            self.assertIn("test 1.4.0 v2 n=1", report.getvalue())
            self.assertIn("verdi giudicati rossi=1/1", report.getvalue())

    def test_constant_class(self):
        self.assertEqual((None, 0, 0), metrics([(0, 0)]))


if __name__ == "__main__":
    unittest.main()
