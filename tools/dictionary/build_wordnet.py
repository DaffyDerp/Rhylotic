#!/usr/bin/env python3
"""Builds Rhylotic's offline dictionary and thesaurus asset from WordNet 3.0.

    python3 -I tools/dictionary/build_wordnet.py <WordNet-3.0/dict> feature/notes/src/main/assets/dictionary/wordnet.rhd

Get the source from https://wordnetcode.princeton.edu/3.0/WordNet-3.0.tar.gz (its dict/ folder).
WordNet 3.0 (Princeton University) is free to use, copy, modify and distribute under its own
permissive licence; the notice is kept in core/designsystem/src/main/assets/licenses/WordNet-3.0.txt
and named in the look-up sheet.

What is kept, so it fits the app's budget (under 4 MB):
- every common word of WordNet: nouns, verbs, adjectives and adverbs. Proper names alone (synsets
  whose every word is capitalised: people, places, works) are left out;
- per sense (synset): its part of speech, its definition (the gloss before the first example), its
  first example (EXAMPLES=0 leaves them out), its words (the synonyms), the antonyms of its words;
- per word: its senses in WordNet's own order, per part of speech, parts of speech ordered by how
  often the word was tagged in each; how it is written when not all lower case ("French");
- the morphological exception lists (geese -> goose, ran -> run). Regular endings are undone in the
  app (Dictionary.kt), as WordNet's morphy does.

The file, read by feature/notes .../dictionary/Dictionary.kt; integers big-endian, varints LEB128:

    "RHD2"
    int lemmas, int senses, int lemmasPerBlock, int lemmaBlocks, int senseBlocks
    lemmaBlocks x { short-prefixed UTF-8 first key, int firstNewSense, int offset, int length }
    senseBlocks x { int firstSense, int offset, int length }
    int vocabOffset, int vocabLength, int exceptionsOffset, int exceptionsLength
    int presetLength, preset bytes (stored as they are: the preset dictionary every block uses)
    then the blocks, each raw-deflated on its own with that preset dictionary:
      vocabulary:  varint n, n x string                     (definition and example tokens, commonest first)
      lemma block: { byte shared, varint n, n key bytes, display, byte parts, parts x { byte pos, varint n, n x varint code } }*
                   the key front-coded: the first `shared` bytes of the key before it (none at a block's
                   start), then n bytes of its own; display: how it is written if not all lower case, or "".
                   code 0: the next sense not yet given to an earlier word (counting from the block's
                   firstNewSense); code k > 0: sense k - 1.
      sense block: { byte pos, tokens definition, tokens example, words, antonyms }*
                   tokens: varint n, n x varint token; words: varint n, the first as the gap from the
                   previous sense's first word (0 at a block's start), the rest as gaps, ascending;
                   antonyms: varint n, n x varint word.
      exceptions:  { inflected, byte pos, varint n, n x base }*
    Strings are varint-length-prefixed UTF-8. Words are numbered in key order; a sense's words always
    include the word that first reached it, so its first word never decreases from sense to sense.
"""
import os
import re
import struct
import sys
import zlib
from collections import Counter, defaultdict
from pathlib import Path

POS_FILES = {"n": "noun", "v": "verb", "a": "adj", "r": "adv"}
POS_CODE = {"n": 0, "v": 1, "a": 2, "s": 2, "r": 3}
LEMMAS_PER_BLOCK = int(os.environ.get("LPB", "256"))
SENSE_BLOCK_BYTES = int(os.environ.get("SBB", "32000"))
EXAMPLES = os.environ.get("EXAMPLES", "1") == "1"
TOKEN = re.compile(r" ?[A-Za-z0-9'\-]+| ?[^A-Za-z0-9'\- ]| ")


def varint(n):
    out = bytearray()
    while True:
        b = n & 0x7F
        n >>= 7
        if n:
            out.append(b | 0x80)
        else:
            out.append(b)
            return bytes(out)


def s(text):
    b = text.encode("utf-8")
    return varint(len(b)) + b


ZDICT = b""


def deflate(raw):
    c = zlib.compressobj(9, zlib.DEFLATED, -15, 9, zdict=ZDICT) if ZDICT else zlib.compressobj(9, zlib.DEFLATED, -15, 9)
    return c.compress(raw) + c.flush()


def clean_word(w):
    # Adjective markers: (a) attributive, (p) predicative, (ip) immediately postnominal.
    for m in ("(a)", "(p)", "(ip)"):
        if w.endswith(m):
            w = w[: -len(m)]
    return w.replace("_", " ")


def read_data(dict_dir):
    synsets = {}
    for pos, name in POS_FILES.items():
        for line in (dict_dir / f"data.{name}").read_text(encoding="latin-1").splitlines():
            if line.startswith("  "):
                continue
            head, _, gloss = line.partition(" | ")
            f = head.split()
            offset, ss_type, w_cnt = f[0], f[2], int(f[3], 16)
            words = [clean_word(f[4 + 2 * i]) for i in range(w_cnt)]
            i = 4 + 2 * w_cnt
            p_cnt = int(f[i]); i += 1
            ptrs = []
            for _ in range(p_cnt):
                ptrs.append((f[i], f[i + 1], f[i + 2], f[i + 3]))
                i += 4
            gloss = gloss.strip()
            definition, example = gloss, ""
            q = gloss.find('; "')
            if q >= 0:
                definition = gloss[:q].strip()
                rest = gloss[q + 2:]
                end = rest.find('"', 1)
                example = rest[1:end] if end > 0 else ""
            elif gloss.startswith('"'):
                definition, example = "", gloss.strip('"; ')
            synsets[(pos, offset)] = dict(pos=POS_CODE[ss_type], words=words, ptrs=ptrs, definition=definition, example=example)
    return synsets


def proper_only(d):
    return all(w[:1].isupper() for w in d["words"])


def main():
    global ZDICT
    dict_dir, out = Path(sys.argv[1]), Path(sys.argv[2])
    syn = read_data(dict_dir)
    for d in syn.values():
        ants = []
        for sym, off, pos, st in d["ptrs"]:
            target = syn.get(("a" if pos == "s" else pos, off))
            if sym == "!" and target is not None:
                t = int(st[2:], 16)
                w = target["words"][t - 1] if 0 < t <= len(target["words"]) else target["words"][0]
                if w not in ants:
                    ants.append(w)
        d["antonyms"] = ants

    entries = defaultdict(list)
    for pos, name in POS_FILES.items():
        for line in (dict_dir / f"index.{name}").read_text(encoding="latin-1").splitlines():
            if line.startswith("  "):
                continue
            f = line.split()
            lemma, synset_cnt, p_cnt = f[0], int(f[2]), int(f[3])
            i = 4 + p_cnt
            tagged = int(f[i + 1])
            offs = [(pos, o) for o in f[i + 2: i + 2 + synset_cnt] if not proper_only(syn[(pos, o)])]
            if offs:
                entries[lemma.replace("_", " ")].append((POS_CODE[pos], offs, tagged))

    for k in entries:
        entries[k].sort(key=lambda p: (-p[2], p[0]))
    keys = sorted(entries)
    lemma_id = {k: n for n, k in enumerate(keys)}
    # How a word is written where it is never written in lower case ("Gothic", "TV").
    display, lower = {}, set()
    for d in syn.values():
        for w in d["words"]:
            if w == w.lower():
                lower.add(w)
            elif w.lower() in lemma_id:
                display.setdefault(w.lower(), w)
    display = {k: v for k, v in display.items() if k not in lower}
    order, ids = [], {}
    for k in keys:
        for _, offs, _ in entries[k]:
            for o in offs:
                if o not in ids:
                    ids[o] = len(order)
                    order.append(o)

    # Definitions and examples as tokens (a word with the space before it, or one mark), commonest first.
    def tokens_of(text):
        t = TOKEN.findall(text)
        assert "".join(t) == text, text
        return t
    counts = Counter()
    for o in order:
        d = syn[o]
        d["dt"] = tokens_of(d["definition"])
        d["et"] = tokens_of(d["example"]) if EXAMPLES else []
        counts.update(d["dt"]); counts.update(d["et"])
    vocab = [t for t, _ in counts.most_common()]
    tok = {t: n for n, t in enumerate(vocab)}

    def tokens(ts):
        return varint(len(ts)) + b"".join(varint(tok[t]) for t in ts)

    # A preset dictionary for every block: a sample of encoded definitions, so even a block's first
    # records find runs to point back at.
    sample = bytearray()
    for o in order[:: max(1, len(order) // 4000)]:
        sample += tokens(syn[o]["dt"])
    ZDICT = bytes(sample[-30_000:])

    lemma_index, new_next = [], 0
    for b in range(0, len(keys), LEMMAS_PER_BLOCK):
        raw, first_new, prevk = bytearray(), new_next, b""
        for k in keys[b: b + LEMMAS_PER_BLOCK]:
            parts = entries[k]
            kb = k.encode(); sh = 0
            while sh < min(len(kb), len(prevk), 255) and kb[sh] == prevk[sh]: sh += 1
            raw += bytes([sh]) + varint(len(kb) - sh) + kb[sh:] + s(display.get(k, "")) + bytes([len(parts)]); prevk = kb
            for pos, offs, _ in parts:
                raw += bytes([pos]) + varint(len(offs))
                for o in offs:
                    if ids[o] == new_next:
                        raw += varint(0)
                        new_next += 1
                    else:
                        raw += varint(ids[o] + 1)
        lemma_index.append((keys[b], first_new, deflate(bytes(raw))))
    assert new_next == len(order)

    sense_blocks, raw, first, prev_min = [], bytearray(), 0, 0
    for n, o in enumerate(order):
        d = syn[o]
        w = sorted({lemma_id[x.lower()] for x in d["words"] if x.lower() in lemma_id})
        assert w and w[0] >= prev_min
        gaps = [w[0] - prev_min] + [w[i] - w[i - 1] for i in range(1, len(w))]
        prev_min = w[0]
        ants = [lemma_id[x.lower()] for x in d["antonyms"] if x.lower() in lemma_id]
        raw += bytes([d["pos"]]) + tokens(d["dt"]) + tokens(d["et"]) + varint(len(gaps)) + b"".join(varint(g) for g in gaps) + varint(len(ants)) + b"".join(varint(a) for a in ants)
        if len(raw) >= SENSE_BLOCK_BYTES:
            sense_blocks.append((first, deflate(bytes(raw))))
            raw, first, prev_min = bytearray(), n + 1, 0
    if raw:
        sense_blocks.append((first, deflate(bytes(raw))))

    vocab_block = deflate(varint(len(vocab)) + b"".join(s(t) for t in vocab))
    exc = bytearray()
    for pos, name in POS_FILES.items():
        for line in (dict_dir / f"{name}.exc").read_text(encoding="latin-1").splitlines():
            f = line.split()
            if len(f) < 2:
                continue
            bases = [x.replace("_", " ") for x in f[1:]]
            exc += s(f[0].replace("_", " ")) + bytes([POS_CODE[pos]]) + varint(len(bases)) + b"".join(s(x) for x in bases)
    exc_block = deflate(bytes(exc))

    header = bytearray(b"RHD2") + struct.pack(">iiiii", len(keys), len(order), LEMMAS_PER_BLOCK, len(lemma_index), len(sense_blocks))
    index_len = sum(2 + len(k.encode("utf-8")) + 12 for k, _, _ in lemma_index) + 12 * len(sense_blocks) + 16
    pos = len(header) + index_len + 4 + len(ZDICT)
    idx = bytearray()
    for k, first_new, blob in lemma_index:
        kb = k.encode("utf-8")
        idx += struct.pack(">H", len(kb)) + kb + struct.pack(">iii", first_new, pos, len(blob))
        pos += len(blob)
    for first, blob in sense_blocks:
        idx += struct.pack(">iii", first, pos, len(blob))
        pos += len(blob)
    idx += struct.pack(">ii", pos, len(vocab_block)); pos += len(vocab_block)
    idx += struct.pack(">ii", pos, len(exc_block))
    assert len(idx) == index_len
    data = (bytes(header + idx) + struct.pack(">i", len(ZDICT)) + ZDICT + b"".join(b for _, _, b in lemma_index)
            + b"".join(b for _, b in sense_blocks) + vocab_block + exc_block)
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_bytes(data)
    print(f"words {sum(len(b) for _, _, b in lemma_index):,} B, senses {sum(len(b) for _, b in sense_blocks):,} B, "
          f"vocabulary {len(vocab_block):,} B ({len(vocab):,} tokens), exceptions {len(exc_block):,} B")
    print(f"{len(keys):,} words, {len(order):,} senses, {len(lemma_index)} word blocks, {len(sense_blocks)} sense blocks: {len(data):,} bytes")


if __name__ == "__main__":
    main()
