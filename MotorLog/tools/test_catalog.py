"""Run from the root with python -m unittest tools.test_catalog."""
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SCRIPT = ROOT / "tools/catalog.py"
ASSET = ROOT / "app/src/main/assets/vehicles.tsv"


class CatalogTest(unittest.TestCase):
    def test_asset_is_current(self):
        before = ASSET.read_bytes()
        subprocess.run([sys.executable, SCRIPT], check=True)
        self.assertEqual(before, ASSET.read_bytes())
        rows = [r.split("\t") for r in before.decode().splitlines()]
        self.assertTrue(all(len(r) == 7 for r in rows))
        self.assertIn(["Ford", "Mondeo", "Mk III рестайлинг", "2005"], [r[1:5] for r in rows])

    def test_bad_rows_do_not_replace_asset(self):
        before = ASSET.read_bytes()
        with tempfile.TemporaryDirectory() as folder:
            csv = Path(folder) / "bad.csv"
            for bad in ["Q1,Ford,Focus,,,,", "Q2,ford,mondeo,,,,", "Q3,Ford,X,,1500,,", "Q4,Ford"]:
                with self.subTest(bad=bad):
                    csv.write_text("id,make,model,generation,year,body,engine\nQ1,Ford,Mondeo,,,,\n" + bad)
                    run = subprocess.run([sys.executable, SCRIPT, csv], capture_output=True)
                    self.assertNotEqual(run.returncode, 0)
                    self.assertIn(b"ValueError", run.stderr)
                    self.assertEqual(before, ASSET.read_bytes())
