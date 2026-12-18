"""Resolve only the Fastmail MCP item over the local HomeAgentic Connect API.
The daemon receives the credential on a dedicated, private file descriptor.
"""
import os
import sys
from pathlib import Path

def main():
    sys.path.insert(0, str(Path.home() / "Code/HomeAgentic/op-connect-items"))
    import op_items as op
    with op.client() as client:
        op.check_vault(client)
        (match,) = op.items_titled(client, "Fastmail MCP")
        item = op.call(client, "GET", op.item_path(match["id"]))
        token = op.field_value(item, "credential")
        endpoints = [url.get("href") for url in item.get("urls", [])]
        endpoints.extend((op.field_value(item, "notesPlain") or "").split())
        if "https://api.fastmail.com/mcp" not in endpoints or not token or not token.isascii() or any(c.isspace() for c in token):
            raise ValueError()
        os.write(3, token.encode("ascii"))

if __name__ == "__main__":
    try:
        main()
    except Exception:
        sys.exit(1)
