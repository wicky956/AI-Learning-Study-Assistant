"""Packs a list of English words with how often they are used into the small file that Spelling.kt reads.

Usage: python3 -I make_words.py frequency_dictionary_en_82_765.txt core/src/main/resources/app/learnstead/core
The list is the one of SymSpell (MIT License), https://github.com/wolfgarbe/SymSpell. The words of subjects.txt are added.
"""
import math, re, sys

words = {}
for line in open(sys.argv[1], encoding="utf-8-sig"):
    parts = line.split()
    if len(parts) == 2 and re.fullmatch("[a-z]+", parts[0]):
        words[parts[0]] = max(1, round(math.log(int(parts[1])) * 8))
# The list is British, and many schoolbooks are American.
for word in "color labor behavior sulfur sulfuric vapor favor favorite flavor harbor honor humor neighbor neighborhood odor rumor tumor vigor armor savior fiber center liter meter theater kilometer centimeter millimeter defense offense gray plow aluminum analyze catalyze paralyze catalog dialog program traveled modeled labeled fulfill skillful".split():
    words.setdefault(word, 120)
for line in open(sys.argv[2] + "/subjects.txt"):
    if not line.startswith("#"):
        for word in re.findall("[a-z]+", line.split("|")[2]):
            words[word] = max(words.get(word, 0), 100)
out, last = bytearray(), ""
for word in sorted(words):
    same = 0
    while same < min(len(last), len(word)) and last[same] == word[same]:
        same += 1
    out += bytes([same, len(word) - same]) + word[same:].encode() + bytes([words[word]])
    last = word
open(sys.argv[2] + "/words.bin", "wb").write(out)
print(len(words), "words,", len(out), "bytes")
