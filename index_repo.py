import sys
from loader import walk_repo, load_file
from chunker import chunk_lines, get_chunk_id
import hashlib
from pathlib import Path
from dotenv import load_dotenv
from pathlib import Path
from vector_store import upsert_file_chunks

CHUNK_SIZE = 50

def index_repo(repo_path: str):
    """
    Orchestrator method to index repo
    """
    file_paths = walk_repo(repo_path)
    repo = Path(repo_path).name

    all_chunks = []

    for path in file_paths:
        lines = load_file(path)
        chunked_lines = chunk_lines(lines, CHUNK_SIZE)
        sha_hash = hashlib.sha256("\n".join(lines).encode("UTF-8")).hexdigest()
        
        for chunk in chunked_lines:
            chunk["hash"] = sha_hash
            chunk["file_path"] = path
            chunk["_id"] = get_chunk_id(repo_path, path, chunk["start"], chunk["end"])
            chunk["repo"] = repo
            chunk["chunk_text"] = f"\\\\ File: {path} Lines({chunk["start"]}-{chunk["end"]}) \n {chunk["chunk_text"]}"
        all_chunks = all_chunks + chunked_lines

    upsert_file_chunks(all_chunks)
        

if __name__ == "__main__":
    load_dotenv()

    try:
        repo_path = sys.argv[1]
    except:
        print("Error: Path of repo to be indexed is required.")
        sys.exit(1)

    sys.exit(index_repo(repo_path))