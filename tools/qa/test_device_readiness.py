import unittest
from device_readiness import verify_state


class ReadinessTest(unittest.TestCase):
    def setUp(self):
        self.args = ['0', 'Started users state: [0=RUNNING_UNLOCKED]', 'showing=false\nsecure=true', 'mWakefulness=Awake']

    def test_valid(self):
        verify_state(*self.args)

    def test_invalid(self):
        for index, value in [(0, '10'), (1, 'Started users state: [0=RUNNING_LOCKED]'),
                             (2, 'showing=true\nsecure=true'), (2, 'showing=false\nsecure=false'),
                             (3, 'mWakefulness=Asleep'), (1, 'State: RUNNING_UNLOCKED')]:
            args = self.args.copy()
            args[index] = value
            with self.subTest(value=value), self.assertRaises(ValueError):
                verify_state(*args)


if __name__ == '__main__':
    unittest.main()
