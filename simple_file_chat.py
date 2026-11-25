from dotenv import load_dotenv
import os
from anthropic import AnthropicFoundry
from pathlib import Path

load_dotenv()

uri="C:\\Workspace\\personal\\ask-my-code\\OrderService.java"

def read_file(uri):
    file_path=Path(uri)

    # if file_path.is_file():
        # print("File Exists")
    # else:
        # print("File not found")

    with open(uri, "r", encoding="UTF-8") as file:
        content = file.read()
    return content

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

def build_first_message(uri, numbered_lines, input_txt):
    question = f"""
        <file path={uri}>
            <code>{numbered_lines}</code>
        </file>\n\n
        Question:{input_txt}
        """
    
    return question

client = AnthropicFoundry(
    base_url=os.environ.get("AZURE_FOUNDRY_BASE_URL"),
    api_key=os.environ.get("AZURE_FOUNDRY_API_KEY")
)

content = read_file(uri)

lines = content.splitlines()
numbered_lines = "\n".join([f"{line_number:4d} | {line}" for line_number, line in enumerate(lines, start=1)])

history = []
session_input_tokens=0
session_output_tokens=0

while True:
    input_txt = input("You: ")

    if not history:
        question = build_first_message(uri, numbered_lines, input_txt)
    else:
        question = input_txt

    history.append({ "role": "user", "content": question })
    message = ask_llm(client, history)
    response_text = "\n".join([content.text for content in message.content if content.type == "text"])
    session_input_tokens+=message.usage.input_tokens
    session_output_tokens+=message.usage.output_tokens
    print(f"""Claude: {response_text}
    Stop Reason: {message.stop_reason}
    Input Tokens: {message.usage.input_tokens}
    Output Tokens: {message.usage.output_tokens}
    Session Input Tokens: {session_input_tokens}
    Session Output Tokens: {session_output_tokens}
    """)
    history.append({ "role": "assistant", "content": response_text })
