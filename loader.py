import os

def walk_repo(repo_path: str) -> list[str]:
    """
    Walk diretory recursively and get list of all file paths
    """
    file_paths:list[str] = []

    for root, dirs, files in os.walk(repo_path):
        for file in files:
            path = os.path.join(root, file)
            file_paths.append(path)

    return file_paths


def load_file(file_path: str) -> list[str]:
    """
    Read file and return list of lines from file
    """
    with open(file_path, "r", encoding="UTF-8") as file:
        lines = file.readlines();

    return lines
