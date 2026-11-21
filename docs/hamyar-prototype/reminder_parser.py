"""B2-12: Text-to-reminder prototype (Hamyar).

Free Persian text -> structured reminder DRAFT (never saved automatically).
Primary: LLM API (Anthropic). Fallback: rule-based parser (no network needed).

Usage:
    python reminder_parser.py "فردا ساعت ۸ صبح قرص فشارم رو یادم بنداز"
    GROQ_API_KEY=... python reminder_parser.py "..."
"""
import json
import os
import re
import sys
from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

TZ = ZoneInfo("Asia/Tehran")
MODEL = os.environ.get("HAMYAR_MODEL", "claude-sonnet-4-6")
REPEATS = {"DAILY", "WEEKLY", "MONTHLY"}
DIGITS = str.maketrans("۰۱۲۳۴۵۶۷۸۹٠١٢٣٤٥٦٧٨٩", "01234567890123456789")

SYSTEM_PROMPT = """You extract a reminder from a Persian (Farsi) sentence.
Current date/time: {now} ({weekday}), timezone Asia/Tehran. Resolve relative
dates (فردا, پس‌فردا, هفته بعد, weekday names) against this. Use the Gregorian
calendar in the output.
Return ONLY one JSON object, no prose, no markdown fences:
{{"title": string (short, in the user's language, without time words or
"remind me" phrases), "date": "YYYY-MM-DD" or null, "time": "HH:MM" (24h) or
null, "repeat": "DAILY" | "WEEKLY" | "MONTHLY" | null}}
Use null when the user did not say it. Never invent a date or time."""

# ---------- rule-based fallback ----------
WEEKDAYS = [("یک[ \u200c]?شنبه", 6), ("دو[ \u200c]?شنبه", 0), ("سه[ \u200c]?شنبه", 1),
            ("چهار[ \u200c]?شنبه", 2), ("پنج[ \u200c]?شنبه", 3), ("جمعه", 4), ("شنبه", 5)]
TIME_RE = re.compile(
    r"(?:ساعت\s*(\d{1,2})(?::(\d{2}))?|\b(\d{1,2}):(\d{2})\b)(\s*و\s*نیم)?")
PM_RE = re.compile(r"بعد[ \u200c]?از[ \u200c]?ظهر|عصر|شب")
STRIP_RE = re.compile(
    r"(?:به\s*من\s*)?(?:یادم\s*(?:بنداز|بیار|باشه)|یاد\s*آوری\s*کن)"
    r"|پس[ \u200c]?فردا|فردا|امروز|هفته\s*(?:بعد|آینده)"
    r"|هر\s*(?:روز|هفته|ماه)|روزانه|هفتگی|ماهانه"
    r"|(?:یک|دو|سه|چهار|پنج)[ \u200c]?شنبه|شنبه|جمعه"
    r"|بعد[ \u200c]?از[ \u200c]?ظهر|صبح|ظهر|عصر|شب")
EDGE_WORDS = {"رو", "را", "که", "لطفا", "لطفاً", "من", "منو", "برام", "و"}


def _rule_based(text, now):
    t = text.translate(DIGITS)
    date = time = repeat = None

    if re.search(r"هر\s*روز|روزانه", t):
        repeat = "DAILY"
    elif re.search(r"هر\s*هفته|هفتگی", t):
        repeat = "WEEKLY"
    elif re.search(r"هر\s*ماه|ماهانه", t):
        repeat = "MONTHLY"

    m = TIME_RE.search(t)
    if m:
        h = int(m.group(1) or m.group(3))
        mi = int(m.group(2) or m.group(4) or 0)
        if m.group(5):
            mi = 30
        if PM_RE.search(t) and h < 12:
            h += 12
        if h < 24 and mi < 60:
            time = f"{h:02d}:{mi:02d}"
    elif re.search(r"ظهر", t) and not PM_RE.search(t):
        time = "12:00"

    day = None
    if re.search(r"پس[ \u200c]?فردا", t):
        day = now.date() + timedelta(days=2)
    elif "فردا" in t:
        day = now.date() + timedelta(days=1)
    elif "امروز" in t:
        day = now.date()
    elif re.search(r"هفته\s*(بعد|آینده)", t):
        day = now.date() + timedelta(days=7)
    else:
        for pat, wd in WEEKDAYS:
            if re.search(pat, t):
                day = now.date() + timedelta(days=(wd - now.weekday()) % 7 or 7)
                break
    if day is None and time and (repeat or True):
        h, mi = map(int, time.split(":"))
        day = now.date() if (h, mi) > (now.hour, now.minute) \
            else now.date() + timedelta(days=1)
    if day:
        date = day.isoformat()

    cleaned = STRIP_RE.sub(" ", TIME_RE.sub(" ", t))
    words = cleaned.split()
    while words and words[0] in EDGE_WORDS:
        words.pop(0)
    while words and words[-1] in EDGE_WORDS:
        words.pop()
    return {"title": " ".join(words), "date": date, "time": time,
            "repeat": repeat}


# ---------- LLM ----------
GROQ_MODEL = os.environ.get("GROQ_MODEL", "llama-3.3-70b-versatile")


def _post(url, headers, body):
    import urllib.request, urllib.error
    headers = {"content-type": "application/json",
               "user-agent": "hamyar-prototype/0.1", **headers}
    req = urllib.request.Request(url, data=json.dumps(body).encode(),
                                 headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=20) as r:
            return json.load(r)
    except urllib.error.HTTPError as e:
        raise RuntimeError(f"HTTP {e.code}: {e.read().decode(errors='replace')[:300]}")


def _llm(text, now):
    system = SYSTEM_PROMPT.format(
        now=now.strftime("%Y-%m-%d %H:%M"), weekday=now.strftime("%A"))
    if os.environ.get("GROQ_API_KEY"):  # Groq: OpenAI-compatible API
        data = _post(
            "https://api.groq.com/openai/v1/chat/completions",
            {"authorization": "Bearer " + os.environ["GROQ_API_KEY"]},
            {"model": GROQ_MODEL, "temperature": 0, "max_tokens": 300,
             "response_format": {"type": "json_object"},
             "messages": [{"role": "system", "content": system},
                          {"role": "user", "content": text}]})
        raw = data["choices"][0]["message"]["content"]
    elif os.environ.get("ANTHROPIC_API_KEY"):
        data = _post(
            "https://api.anthropic.com/v1/messages",
            {"x-api-key": os.environ["ANTHROPIC_API_KEY"],
             "anthropic-version": "2023-06-01"},
            {"model": MODEL, "max_tokens": 300, "system": system,
             "messages": [{"role": "user", "content": text}]})
        raw = "".join(b.get("text", "") for b in data["content"])
    else:
        raise RuntimeError("no GROQ_API_KEY / ANTHROPIC_API_KEY set")
    raw = re.sub(r"```(?:json)?", "", raw).strip()
    return json.loads(raw)


def _validate(d):
    if not isinstance(d, dict) or not isinstance(d.get("title"), str) \
            or not d["title"].strip():
        raise ValueError("bad title")
    if d.get("date") and not re.fullmatch(r"\d{4}-\d{2}-\d{2}", d["date"]):
        raise ValueError("bad date")
    if d.get("time") and not re.fullmatch(r"([01]\d|2[0-3]):[0-5]\d", d["time"]):
        raise ValueError("bad time")
    if d.get("repeat") not in REPEATS | {None}:
        raise ValueError("bad repeat")
    return {k: d.get(k) or None for k in ("title", "date", "time", "repeat")}


def parse_reminder(text, now=None, use_llm=True):
    now = now or datetime.now(TZ)
    source, note = "rule_based", None
    try:
        if not use_llm:
            raise RuntimeError("LLM disabled")
        draft = _validate(_llm(text, now))
        source = "llm"
    except Exception as e:  # network, key, bad JSON -> fallback (see B1-13)
        note = f"fallback: {type(e).__name__}: {e}"
        draft = _rule_based(text, now)
        draft["title"] = draft["title"] or text.strip()
        draft = _validate(draft)
    draft["missing"] = [k for k in ("date", "time") if not draft[k]]
    draft.update(source=source, needs_confirmation=True, note=note)
    return draft


if __name__ == "__main__":
    print(json.dumps(parse_reminder(" ".join(sys.argv[1:])),
                     ensure_ascii=False, indent=2))
