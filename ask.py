from vector_store import search_documents
import os
from dotenv import load_dotenv
from anthropic import AnthropicFoundry
import sys


load_dotenv()


def ask_llm(client, history):
    message = client.messages.create(
    max_tokens=1024,
    system="""You are an senior developer who has expertise in understanding given code and answering questions related to it accurately.
    Rules: 
        1. Answer only from given code. If answer is not found then explicitely inform that answer not found.
        2. Answer only from code inside <code></code> block do not invent methods or classes.
        3. Refer to line numbers (Each line has line number on left)
        3. Provide answers in brief unless detailed answers are explicitely asked in question 
    """,
    messages=history,
    model=os.environ.get("AZURE_FOUNDRY_DEPLOYMENT")
    )
    return message

client = AnthropicFoundry(
    base_url=os.environ.get("AZURE_FOUNDRY_BASE_URL"),
    api_key=os.environ.get("AZURE_FOUNDRY_API_KEY")
)



history = []

while(True):
    query = input("You: ")
    
    if(query == "/reset"):
        print("Resetting memory...")
        history = []
        continue

    if(query == "/exit"):
        print("Closing chat...")
        sys.exit(0)

    docs = search_documents(query)

    prompt = f"""
    Question: {query}

    {
        "\n\n\n".join([f"<file path=\"{doc.get("file_path")}\">\n<code start={doc.get("start")} end={doc.get("end")}>{doc.get("chunk_text")}</code>\n</file>" for doc in docs])
    }
    """

    history.append({"role": "user", "content": prompt})
    response = ask_llm(client, history)
    full_response = "\n".join([content.text for content in response.content])
    history.append({"role": "assistant", "content": full_response})
    print(f"AskMyCode: {full_response}")