import unittest
from datetime import datetime
from reminder_parser import parse_reminder, TZ

NOW = datetime(2026, 11, 20, 10, 0, tzinfo=TZ)  # Friday
CASES = [
    ("فردا ساعت ۸ صبح قرص فشارم رو یادم بنداز",
     "قرص فشارم", "2026-11-21", "08:00", None),
    ("پس‌فردا ساعت 5 عصر دکتر قلب", "دکتر قلب", "2026-11-22", "17:00", None),
    ("هر روز ساعت ۹ شب قرص قند یادم بنداز", "قرص قند", "2026-11-20", "21:00", "DAILY"),
    ("دوشنبه ساعت ۱۰ و نیم صبح آزمایش خون", "آزمایش خون", "2026-11-23", "10:30", None),
    ("هفته بعد ساعت 14:00 ویزیت دکتر", "ویزیت دکتر", "2026-11-27", "14:00", None),
    ("امروز ساعت ۷ عصر به مادرم زنگ بزنم", "به مادرم زنگ بزنم", "2026-11-20", "19:00", None),
    ("هر هفته جمعه ساعت 6 صبح پیاده‌روی", "پیاده‌روی", "2026-11-27", "06:00", "WEEKLY"),
]

class T(unittest.TestCase):
    def test_cases(self):
        for text, title, date, time, rep in CASES:
            with self.subTest(text):
                d = parse_reminder(text, NOW, use_llm=False)
                self.assertEqual((d["title"], d["date"], d["time"], d["repeat"]),
                                 (title, date, time, rep))
    def test_missing_time(self):
        d = parse_reminder("فردا دکتر چشم", NOW, use_llm=False)
        self.assertEqual(d["missing"], ["time"])
    def test_no_datetime(self):
        d = parse_reminder("خرید نان", NOW, use_llm=False)
        self.assertEqual(d["missing"], ["date", "time"])
        self.assertTrue(d["needs_confirmation"])

if __name__ == "__main__":
    unittest.main()
