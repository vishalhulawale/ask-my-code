from itertools import batched
from pathlib import Path

def chunk_lines(lines: list[str], chunk_size:int) -> list[dict]:
    """
    Chunk file into groups of chunk_size 
    """
    chunked_lines = []

    for index, chunk in enumerate(batched(lines, chunk_size)):
        start = index * chunk_size + 1
        content = "".join(chunk)
        end = start + len(chunk) - 1

        chunked_lines.append({
            "start": start,
            "end": end,
            "chunk_text": content
        })

    return chunked_lines


def get_chunk_id(repo_path: str, file_path:str, line_start: int, line_end:int):
    """
    Generated unique identifier for chunk
    """
    repo_name = Path(repo_path).name
    relative_path = Path(file_path).relative_to(Path(repo_path))
    return f"{repo_name}:{relative_path}:L{line_start}-L{line_end}"