"""Source guards and isolated layout-policy cases, not Android UI validation."""
from pathlib import Path
root = Path(__file__).resolve().parents[1]
message = (root / 'TMessagesProj/src/main/java/org/telegram/messenger/MessageObject.java').read_text()
cell = (root / 'TMessagesProj/src/main/java/org/telegram/ui/Cells/ChatMessageCell.java').read_text()
helper = message.split('public boolean hasRtlTrailingTextSegment() {', 1)[1].split('    public int lastLineWidth;', 1)[0]
assert 'textLayoutBlocks.get(textLayoutBlocks.size() - 1)' in helper
assert 'block.directionFlags & TextLayoutBlock.FLAG_RTL' in helper
assert 'layout.getParagraphDirection(line) == Layout.DIR_RIGHT_TO_LEFT' in helper
assert 'richLayout != null' in helper
calc = cell.split('private void calcBackgroundWidth(', 1)[1].split('public boolean setHighlightedText', 1)[0]
assert calc.count('currentMessageObject.hasRtlTrailingTextSegment()') == 1
assert 'newLineForTime = maxWidth - lastLineWidth < timeMore || currentMessageObject.hasRtl;' in calc # reactions retain existing placement
assert 'currentMessageObject.richLayout.forceNewLineForTime()' in calc
assert 'if (isCompactTimeInName())' in calc
assert 'totalHeight += dp(newLineForTimeDp)' in calc
assert 'Math.max(maxChildWidth, lastLineWidth) + dp(31)' in calc

def trailing(blocks, rich=False):
    return not rich and bool(blocks) and (blocks[-1][0] or any(d == -1 for d in blocks[-1][1]))
cases = [([], False, False), ([(False, [1])], False, False),
         ([(True, [-1])], False, True), # short Arabic, legacy hasRtl may be false
         ([(False, [-1])], False, True), # paragraph fallback
         ([(True, [-1]), (False, [1])], False, False), # last segment wins
         ([(False, [1]), (True, [-1])], False, True),
         ([(True, [1,-1,1])], False, True), # mixed segment
         ([(True, [-1])], True, False), # rich layout owns status
         ([(False, [])], False, False)]
for blocks, rich, expected in cases:
    assert bool(trailing(blocks, rich)) == expected
print('PASS: 9 isolated trailing-segment cases and source guards; device rendering not tested')
