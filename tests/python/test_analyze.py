"""evaluation/analyze.py on a small made-up log (test data only)."""
import importlib.util
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
spec = importlib.util.spec_from_file_location("analyze", ROOT / "evaluation" / "analyze.py")
analyze = importlib.util.module_from_spec(spec)
sys.modules["analyze"] = analyze  # dataclasses look the module up while the class is built
spec.loader.exec_module(analyze)

SESSION = """time,elapsed_ms,event,customer,detail
t,0,task_start,Mona,task=1
t,1000,quantity,Mona,dish=0;from=0;to=1
t,2000,quantity,Mona,dish=0;from=1;to=0
t,2000,correction,Mona,type=reversal;dish=0
t,3000,allergy_warning,Mona,dishes=1
t,4000,allergy_override,Mona,dishes=1
t,42000,order_sent,Mona,id=1;lines=1;total=45;allergy_overridden=true
t,45000,task_end,Mona,task=1
t,46000,help_sent,Mona,id=1;reason=ALLERGY;trigger=GESTURE;conflicts=0
t,58000,help_ack,Mona,id=1;ms=12000;reason=ALLERGY;trigger=GESTURE;alerts=1
t,59000,expression_signal,Mona,state=neutral
"""
SUS = "time,session,q1,q2,q3,q4,q5,q6,q7,q8,q9,q10,score\nt,s,4,1,5,2,4,1,5,1,4,2,87.5\nt,s,3,3,3,3,3,3,3,3,3,3,50.0\n"


class AnalyzeTest(unittest.TestCase):
    def setUp(self):
        self.dir = Path(tempfile.mkdtemp())
        (self.dir / "session_a.csv").write_text(SESSION, encoding="utf-8")
        (self.dir / "sus.csv").write_text(SUS, encoding="utf-8")

    def test_session_numbers(self):
        s = analyze.read_session(self.dir / "session_a.csv")
        self.assertEqual(s.task_seconds, {1: 45.0})
        self.assertEqual(s.first_order_seconds, 42.0)
        self.assertEqual((s.corrections, s.quantity_changes), (1, 2))
        self.assertEqual((s.allergy_warnings, s.allergy_overrides), (1, 1))
        self.assertEqual(s.help_triggers, {"GESTURE": 1})
        self.assertEqual(s.help_ack_seconds, [12.0])
        self.assertEqual(s.expression_events, 1)

    def test_sus(self):
        self.assertEqual(analyze.read_sus(self.dir / "sus.csv"), [87.5, 50.0])
        self.assertEqual(analyze.sus_score([5, 1] * 5), 100.0)
        with self.assertRaises(ValueError):
            analyze.sus_score([3] * 9)

    def test_report_and_charts(self):
        sessions = [analyze.read_session(self.dir / "session_a.csv")]
        text = analyze.report(sessions, [87.5, 50.0])
        self.assertIn("Error rate (corrections / quantity changes): 0.50", text)
        self.assertIn("SUS: n=2  mean=68.8", text)
        analyze.CHARTS = self.dir / "charts"
        saved = analyze.charts(sessions, [87.5, 50.0])
        self.assertEqual(sorted(p.name for p in saved), ["help_ack.png", "sus.png", "task_times.png"])


if __name__ == "__main__":
    unittest.main()
