import unittest
from g2_instrumentation import verify_result
class ResultTests(unittest.TestCase):
    def test_raw_success(self):
        for mode in ('engine','network'):
            verify_result(0,'INSTRUMENTATION_STATUS: stream=\nPASS intermediate\nINSTRUMENTATION_STATUS_CODE: 1\nINSTRUMENTATION_RESULT: stream=\nPASS G2 '+mode+' probe\nINSTRUMENTATION_CODE: -1\n',mode)
    def test_pretty_output_not_sufficient(self):
        with self.assertRaises(AssertionError):verify_result(0,'PASS G2 engine probe\n','engine')
    def test_failure_code(self):
        with self.assertRaises(AssertionError):verify_result(0,'PASS G2 engine probe\nINSTRUMENTATION_CODE: 0\n','engine')
    def test_missing_marker(self):
        with self.assertRaises(AssertionError):verify_result(0,'INSTRUMENTATION_CODE: -1\n','engine')
    def test_nonzero_exit(self):
        with self.assertRaises(AssertionError):verify_result(1,'PASS G2 engine probe\nINSTRUMENTATION_CODE: -1\n','engine')
    def test_conflicting_result(self):
        with self.assertRaises(AssertionError):verify_result(0,'PASS G2 engine probe\nINSTRUMENTATION_CODE: 0\nINSTRUMENTATION_CODE: -1\n','engine')
    def test_reported_failure(self):
        with self.assertRaises(AssertionError):verify_result(0,'FAIL G2 probe error\nPASS G2 engine probe\nINSTRUMENTATION_CODE: -1\n','engine')
if __name__=='__main__':unittest.main()
