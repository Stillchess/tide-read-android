import unittest
from video_report import parse


class ReportTest(unittest.TestCase):
    def test_repeats_resumes_and_partial_sessions(self):
        lines = """start=1 item=1 origin=search cover=99 resumed=false
run=11
start=1 item=1 origin=search cover=133 resumed=false
sample=1 total=null clock=false range=false bars=0 hints=false
end=1 reason=interrupted
start=2 item=1 origin=search cover=133 resumed=true
sample=2 total=100 clock=true range=true bars=1 hints=true
start=3 item=1 origin=search cover=null resumed=false
sample=3 total=null clock=false range=true bars=1 hints=false
run=12
start=1 item=1 origin=feed cover=null resumed=false
sample=1 total=200 clock=true range=false bars=1 hints=true
end=1 reason=target""".splitlines()
        result = parse(lines)
        self.assertEqual(result[("11", "search", "1")], {"cover", "range", "bar", "sample"})
        self.assertEqual(result[("12", "feed", "1")], {"bar", "clock", "hints", "sample", "total"})
        self.assertEqual(len(result), 2)


if __name__ == "__main__":
    unittest.main()
