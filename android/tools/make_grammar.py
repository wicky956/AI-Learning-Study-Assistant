"""Packs the English word class model of Apache OpenNLP (Apache License 2.0) into the small file that Grammar.kt reads.

Usage: python3 -I make_grammar.py pos.model core/src/main/resources/app/learnstead/core/grammar.bin
pos.model is inside opennlp-en-ud-ewt-pos-1.3-2.5.4.bin of org.apache.opennlp:opennlp-models-pos-en:1.3.0 (Maven Central).
"""
import struct, sys

data = open(sys.argv[1], "rb").read()
at = 0


def take(kind):
    global at
    value, = struct.unpack_from(">" + kind, data, at)
    at += struct.calcsize(kind)
    return value


def text():
    global at
    size = take("H")
    at += size
    return data[at - size:at].decode()


assert text() == "GIS"
take("i"), take("d")
tags = [text() for _ in range(take("i"))]
patterns = [list(map(int, text().split())) for _ in range(take("i"))]
names = [text() for _ in range(take("i"))]
features = {}
rows = iter(names)
for count, *outcomes in patterns:
    for _ in range(count):
        features[next(rows)] = [(o, take("d")) for o in outcomes]
assert at == len(data)

# A weight becomes one byte. Weights that round to nothing are left out.
scale = max(abs(w) for all_ in features.values() for _, w in all_) / 127
out = bytearray(struct.pack(">fB", scale, len(tags)))
for tag in tags:
    out += bytes([len(tag)]) + tag.encode()
kept = {f: [(o, round(w / scale)) for o, w in ws if round(w / scale)] for f, ws in features.items()}
kept = {f: ws for f, ws in kept.items() if ws}
out += struct.pack(">i", len(kept))
last = b""
for name in sorted(kept, key=str.encode):
    raw = name.encode()
    same = 0
    while same < min(len(last), len(raw), 255) and last[same] == raw[same]:
        same += 1
    out += bytes([same, len(raw) - same]) + raw[same:] + bytes([len(kept[name])])
    for o, w in kept[name]:
        out += struct.pack("Bb", o, w)
    last = raw
open(sys.argv[2], "wb").write(out)
print(len(names), "features,", len(kept), "kept,", len(out), "bytes, scale", scale, tags)
