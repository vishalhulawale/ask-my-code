import sys
from loader import walk_repo, load_file
from chunker import chunk_lines, get_chunk_id
import hashlib
from pathlib import Path
from dotenv import load_dotenv
from pathlib import Path
from vector_store import upsert_file_chunks, delete_documents
import uuid
import json

CHUNK_SIZE = 50
REPOS_FILE_NAME = "repos.json"

def index_repo(repo_path: str):
    """
    Orchestrator method to index repo
    """
    full_path = str(Path(repo_path).resolve())

    try:
        with open(REPOS_FILE_NAME, "r", encoding="UTF-8") as readonlyfile:
            data = json.load(readonlyfile)
    except FileNotFoundError:
        data = {}

    existing_repos = {
        (str(Path(path).resolve())): repo_id
        for path, repo_id in data.items()
    }

    if full_path not in existing_repos:
        print("This is new repo.")
        repo_id = str(uuid.uuid4())
    else:
        repo_id = existing_repos[full_path]
        print("This is existing repo.")
        try:
            with open(f"{repo_id}.json", "r", encoding="UTF-8") as readonlyfile:
                existing_files_from_repo = json.load(readonlyfile)
        except FileNotFoundError:
            existing_files_from_repo = {}

    file_paths = walk_repo(repo_path)
    repo = Path(repo_path).name

    all_chunks = []
    updated_file_count=0;
    for path in file_paths:
        lines = load_file(path)
        chunked_lines = chunk_lines(lines, CHUNK_SIZE)
        sha_hash = hashlib.sha256("\n".join(lines).encode("UTF-8")).hexdigest()
        full_file_path = str(Path(path).resolve())

        if existing_files_from_repo.get(full_file_path) == sha_hash:
            continue
        else:
            print(f"File {path} has changed")
            existing_files_from_repo[full_file_path] = sha_hash
            updated_file_count += 1
            del_res = delete_documents(path)           
            print(f"Deleted: {del_res.matched_records} chunks")
        
        for chunk in chunked_lines:
            chunk["hash"] = sha_hash
            chunk["file_path"] = path
            chunk["_id"] = get_chunk_id(repo_path, path, chunk["start"], chunk["end"])
            chunk["repo"] = repo
            chunk["chunk_text"] = f"\\\\ File: {path} Lines({chunk["start"]}-{chunk["end"]}) \n {chunk["chunk_text"]}"
        all_chunks = all_chunks + chunked_lines

    if full_path not in existing_repos:
        existing_repos[full_path] = repo_id

        # Write identifier to repos.json
        with open(REPOS_FILE_NAME, "w", encoding="UTF-8") as file:
            json.dump(existing_repos, file, indent=4)

    if(updated_file_count > 0):
        upsert_file_chunks(all_chunks)
        # Write identifier to <repo_id>.json
        with open(f"{repo_id}.json", "w", encoding="UTF-8") as file:
            json.dump(existing_files_from_repo, file, indent=4)

    

if __name__ == "__main__":
    load_dotenv()

    try:
        repo_path = sys.argv[1]
    except:
        print("Error: Path of repo to be indexed is required.")
        sys.exit(1)

    sys.exit(index_repo(repo_path))