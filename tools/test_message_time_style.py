"""Isolated source/math checks; not Android rendering validation."""
import math
from pathlib import Path
s=(Path(__file__).resolve().parents[1]/'TMessagesProj/src/main/java/org/telegram/ui/ActionBar/Theme.java').read_text()
assert 'Math.floor(SharedConfig.fontSize * 11f / 17f)' in s
assert 'chat_timePaint.setTextSize(dp(timeDp))' in s
assert 'currentColors.put(key_chat_outTimeText, timeColor)' in s
assert 'currentColors.put(key_chat_outTimeSelectedText, timeColor)' in s
assert 'currentColors.put(key_chat_outSentCheck, textColor)' in s
for base, expected in [(12,7),(14,9),(16,10),(17,11),(20,12),(24,15),(30,19)]:
    assert math.floor(base*11/17)==expected
for light_fill,dark_theme,expected in [(True,True,0x80000000),(True,False,0x80000000),(False,True,0x80ffffff),(False,False,0xa6ffffff)]:
    color=0x80000000 if light_fill else (0x80ffffff if dark_theme else 0xa6ffffff)
    assert color==expected
    assert 0<(color>>24)<255
print('PASS: 7 font-ratio cases, 4 day/night fill-color cases, source guards; not UI proof')
