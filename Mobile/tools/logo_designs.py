"""Candidate pixel-art logos (24x24). Each design is a function that paints a grid.
Usage: python3 tools/logo_designs.py <out_dir>   -> writes a.png, b.png, c.png and sheet.png
"""
import os, struct, sys, zlib

N = 24


class Grid:
    def __init__(self, bg):
        self.px = [[bg] * N for _ in range(N)]

    def rect(self, x, y, w, h, c):
        for j in range(y, y + h):
            for i in range(x, x + w):
                if 0 <= i < N and 0 <= j < N:
                    self.px[j][i] = c

    def dot(self, x, y, c):
        self.rect(x, y, 1, 1, c)


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))


def design_a():
    """Sunset Highway: front view of the red car driving toward a retro sun."""
    g = Grid("#14101E")
    for y, c in [(0, "#2B1055"), (1, "#2B1055"), (2, "#3D1460"), (3, "#3D1460"), (4, "#5A1A63"), (5, "#5A1A63"),
                 (6, "#7A1F5C"), (7, "#7A1F5C"), (8, "#A82C5A"), (9, "#A82C5A"), (10, "#D9475A"), (11, "#FF7A45")]:
        g.rect(0, y, N, 1, c)
    for y in range(4, 12):  # sun, with retro stripe gaps
        for x in range(N):
            if (x - 11.5) ** 2 + (y - 10) ** 2 <= 30 and y not in (8, 10):
                g.dot(x, y, "#FFD23F" if y < 7 else "#FFB13F")
    for y in range(12, N):  # road in perspective
        half = 1 + (y - 12) * 0.95
        l, r = int(11.5 - half), int(12.5 + half)
        g.rect(l, y, r - l, 1, "#3A3A3A")
        g.dot(l, y, "#CC3333" if y % 2 else "#FFFFFF")
        g.dot(r - 1, y, "#CC3333" if y % 2 else "#FFFFFF")
        if y % 3 != 0:
            g.dot(11, y, "#FFFFFF"); g.dot(12, y, "#FFFFFF")
    # Car (front view)
    g.rect(8, 13, 8, 1, "#C62828")          # roof
    g.rect(7, 14, 10, 2, "#99DDFF")         # windshield
    g.rect(7, 14, 1, 2, "#C62828"); g.rect(16, 14, 1, 2, "#C62828")
    g.rect(5, 16, 14, 4, "#FF3333")         # body
    g.rect(6, 17, 3, 1, "#FFFFCC"); g.rect(15, 17, 3, 1, "#FFFFCC")  # headlights
    g.rect(10, 17, 4, 2, "#7F0000")         # grille
    g.rect(5, 19, 14, 1, "#C62828")         # bumper shade
    g.rect(5, 20, 3, 2, "#111111"); g.rect(16, 20, 3, 2, "#111111")  # wheels
    return g


def design_b():
    """Speed Dash: side view of the red car with speed lines, on the app's dark purple."""
    g = Grid("#241C35")
    g.rect(0, 17, N, 4, "#3A3A3A")
    for x in range(0, N, 6):
        g.rect(x + 1, 19, 3, 1, "#FFFFFF")
    for y, x0, w in [(8, 0, 4), (10, 1, 3), (12, 0, 5), (14, 2, 3)]:
        g.rect(x0, y, w, 1, "#FFD23F")
    # body
    g.rect(9, 8, 7, 1, "#FF3333")
    g.rect(8, 9, 9, 3, "#FF3333")
    g.rect(9, 9, 3, 2, "#99DDFF"); g.rect(13, 9, 3, 2, "#99DDFF")   # windows
    g.rect(5, 12, 17, 3, "#FF3333")
    g.rect(5, 14, 17, 1, "#C62828")
    g.dot(21, 12, "#FFFFCC"); g.dot(21, 13, "#FFFFCC")             # headlight
    g.dot(5, 12, "#7F0000")                                         # tail light
    g.rect(7, 15, 3, 3, "#111111"); g.dot(8, 16, "#9E9E9E")        # wheels
    g.rect(17, 15, 3, 3, "#111111"); g.dot(18, 16, "#9E9E9E")
    g.rect(1, 15, 3, 1, "#00E5FF"); g.rect(3, 13, 2, 1, "#00E5FF")  # nitro puff
    return g


def design_c():
    """Rush Badge: chequered flag band, big front-view car, yellow sticker background."""
    g = Grid("#FFD23F")
    for x in range(N):
        for y in range(0, 6):
            if (x // 3 + y // 3) % 2 == 0:
                g.dot(x, y, "#111111")
            else:
                g.dot(x, y, "#FFFFFF")
    g.rect(0, 6, N, 1, "#111111")
    # Car front, larger
    g.rect(7, 9, 10, 1, "#111111")
    g.rect(6, 10, 12, 1, "#111111"); g.rect(7, 10, 10, 1, "#C62828")
    g.rect(5, 11, 14, 3, "#111111"); g.rect(6, 11, 12, 3, "#99DDFF")
    g.rect(2, 14, 20, 1, "#111111")
    g.rect(2, 15, 20, 5, "#FF3333"); g.rect(1, 15, 1, 5, "#111111"); g.rect(22, 15, 1, 5, "#111111")
    g.rect(3, 16, 4, 2, "#FFFFCC"); g.rect(17, 16, 4, 2, "#FFFFCC")
    g.rect(9, 16, 6, 3, "#7F0000"); g.rect(10, 17, 4, 1, "#111111")
    g.rect(2, 19, 20, 1, "#C62828")
    g.rect(1, 20, 22, 1, "#111111")
    g.rect(2, 21, 4, 2, "#111111"); g.rect(18, 21, 4, 2, "#111111")
    return g


def png(grid, size, path):
    rows = []
    for y in range(size):
        r = bytearray([0])
        for x in range(size):
            r += bytes(rgb(grid.px[y * N // size][x * N // size]))
        rows.append(bytes(r))
    def chunk(t, d):
        c = t + d
        return struct.pack(">I", len(d)) + c + struct.pack(">I", zlib.crc32(c) & 0xFFFFFFFF)
    data = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 2, 0, 0, 0)) + \
        chunk(b"IDAT", zlib.compress(b"".join(rows), 9)) + chunk(b"IEND", b"")
    with open(path, "wb") as f:
        f.write(data)


DESIGNS = {"a": design_a, "b": design_b, "c": design_c}

if __name__ == "__main__":
    out = sys.argv[1]
    os.makedirs(out, exist_ok=True)
    for k, fn in DESIGNS.items():
        png(fn(), 384, os.path.join(out, f"{k}.png"))
    print("written", out)
