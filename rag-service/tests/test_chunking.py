from chunking import chunk


def test_empty():
    assert chunk("  \n ") == []


def test_respects_size():
    text = "\n".join(f"line {i} " + "word " * 30 for i in range(20)) + "\n" + "x" * 2000
    assert all(len(c) <= 600 for c in chunk(text))


def test_keeps_every_line():
    lines = [f"skill-{i}" for i in range(300)]
    joined = "\n".join(chunk("\n".join(lines)))
    assert all(l in joined for l in lines)
