import unittest
from g2_focus import focused_owner,package_uid
PKG='com.archimede.drivedab'
UID=10152
def fixture(title='Radio Internet',owner=PKG,uid=UID,focus='aa12'):
    return f"""  mCurrentFocus=Window{{{focus} u0 {title}}}
  Window #0 Window{{aa12 u0 {title}}}:
    mOwnerUid={uid} showForAllUsers=false package={owner} appop=NONE
  Window #1 Window{{bb34 u0 {PKG}/.MainActivity}}:
    mOwnerUid={UID} showForAllUsers=false package={PKG} appop=NONE
"""
class OwnershipTests(unittest.TestCase):
    def test_dialog_and_activity(self):
        for title in ('Radio Internet',PKG+'/.MainActivity'):
            self.assertTrue(focused_owner(fixture(title),PKG,UID)[1])
    def test_lookalike_dialog_rejected(self):
        self.assertFalse(focused_owner(fixture(owner='com.other.app'),PKG,UID)[1])
        self.assertFalse(focused_owner(fixture(uid=12345),PKG,UID)[1])
    def test_missing_focus_rejected(self):
        self.assertFalse(focused_owner(fixture(focus='ab00'),PKG,UID)[1])
    def test_exact_package_uid(self):
        self.assertEqual(package_uid('package:'+PKG+' uid:10152\npackage:'+PKG+'.other uid:10153',PKG),UID)
        with self.assertRaises(AssertionError):
            package_uid('package:'+PKG+'.other uid:10153',PKG)
if __name__=='__main__':unittest.main()
