from pinecone import Pinecone
import os
import time


pc = Pinecone(api_key = os.environ.get("PINECONE_API_KEY"))

def upsert_file_chunks(chunk_list: list[dict]):
    """
    Upsert chunks in pinecone db
    """
    index = pc.index("ask-my-code")
    result = index.documents.batch_upsert(namespace = "shopkart-api", documents = chunk_list)

    for attempt in range(3):
        if not result.has_errors:
            break
        else:
            retryable = [item for err in result.errors if err.retryable for item in err.items]
            if not retryable:
                break
            time.sleep(2**attempt)
            result = index.documents.batch_upsert(namespace = "shopkart-api", documents = retryable)
