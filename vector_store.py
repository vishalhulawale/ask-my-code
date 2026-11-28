from pinecone import Pinecone, EmbedQuery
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

def search_documents(query: str):
    """
    Search documents based on user query
    """
    index = pc.index("ask-my-code")
    matched_documents = index.documents.search(
        namespace="shopkart-api",
        top_k=5,
        score_by=[EmbedQuery(
            field="chunk_text",
            query=query
        )],
        include_fields=["chunk_text", "file_path", "start", "end"]
    )

    return matched_documents.matches

def delete_documents(file_path:str):
    """
    Search and delete records using file_path
    """
    index = pc.index("ask-my-code")
    return index.documents.delete(namespace="shopkart-api", filter={"file_path": {"$eq": file_path}})

