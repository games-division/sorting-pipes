"""Minimal Minecraft RCON client. Usage: python3 -I rcon.py <port> <password> <command> [<command> ...]
Each argument is one command; a command of the form 'sleep:N' waits N seconds instead."""
import socket, struct, sys, time

port, password, cmds = int(sys.argv[1]), sys.argv[2], sys.argv[3:]
s = socket.create_connection(("127.0.0.1", port), timeout=10)

def send(rid, typ, body):
    data = struct.pack("<ii", rid, typ) + body.encode() + b"\x00\x00"
    s.sendall(struct.pack("<i", len(data)) + data)
    ln = struct.unpack("<i", s.recv(4))[0]
    buf = b""
    while len(buf) < ln:
        buf += s.recv(ln - len(buf))
    return buf[8:-2].decode(errors="replace")

send(1, 3, password)
for c in cmds:
    if c.startswith("sleep:"):
        time.sleep(float(c[6:]))
        continue
    out = send(2, 2, c)
    print(f"> {c}\n  {out}")
