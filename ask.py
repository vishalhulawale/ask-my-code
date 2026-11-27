from vector_store import search_documents
import os
from dotenv import load_dotenv
from anthropic import AnthropicFoundry


load_dotenv()

query = "Where and how I have handled exceptions?"

docs = search_documents(query)

propmt = f"""
Question: {query}

{
    "\n\n\n".join([f"<file path=\"{doc.get("file_path")}\">\n<code start={doc.get("start")} end={doc.get("end")}>{doc.get("chunk_text")}</code>\n</file>" for doc in docs])
}
"""

def ask_llm(client):
    message = client.messages.create(
    max_tokens=1024,
    system="""You are an senior developer who has expertise in understanding given code and answering questions related to it accurately.
    Rules: 
        1. Answer only from given code. If answer is not found then explicitely inform that answer not found.
        2. Answer only from code inside <code></code> block do not invent methods or classes.
        3. Refer to line numbers (Each line has line number on left)
        3. Provide answers in brief unless detailed answers are explicitely asked in question 
    """,
    messages=[{
        "role":"user",
        "content": propmt
    }],
    model=os.environ.get("AZURE_FOUNDRY_DEPLOYMENT")
    )
    return message

client = AnthropicFoundry(
    base_url=os.environ.get("AZURE_FOUNDRY_BASE_URL"),
    api_key=os.environ.get("AZURE_FOUNDRY_API_KEY")
)

response = ask_llm(client)

for content in response.content:
    print(content.text)