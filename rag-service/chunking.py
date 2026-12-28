def chunk(text: str, size: int = 600, overlap: int = 100) -> list[str]:
    """Pack whole lines into chunks of about `size` characters, carrying a little overlap."""
    if not 0 <= overlap < size:
        raise ValueError("overlap must be smaller than size")
    lines = []
    for line in (l.strip() for l in text.splitlines()):
        while len(line) > size:
            cut = line.rfind(" ", overlap + 1, size)
            cut = cut if cut > 0 else size
            lines.append(line[:cut].strip())
            line = line[cut - overlap:].strip()
        if line:
            lines.append(line)
    chunks, current = [], ""
    for line in lines:
        if current and len(current) + len(line) + 1 > size:
            chunks.append(current)
            tail = current[-overlap:] if overlap else ""
            current = tail if len(tail) + len(line) + 1 <= size else ""
        current = f"{current}\n{line}" if current else line
    if current:
        chunks.append(current)
    return chunks
