#!/usr/bin/env python3
"""Lines up java.tsv and csharp.tsv (id TAB field TAB value) and reports
every difference, grouped by field. Usage: compare.py java.tsv csharp.tsv report.md

Values compare exactly, except: float arrays compare after rounding each side
to float32 (both print round-trip strings, but Java and .NET spell some
floats differently), and doubles that are equal as doubles count as equal
whatever their spelling.

Doubles that differ only in their last few bits (relative difference at most
NOISE) are counted separately as floating-point noise: the JVM and .NET use
different sine/cosine/atan implementations, which can disagree in the last
bit. Noise never changes a time, a rating or any text, which all compare
exactly.
"""
import collections
import datetime
import struct
import sys


def load(path):
    rows = collections.OrderedDict()
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.rstrip("\n")
            if not line:
                continue
            i, k, v = line.split("\t", 2)
            rows[(i, k)] = v
    return rows


def num(v):
    try:
        return float(v)
    except ValueError:
        return None


NOISE = 1e-12


def noise(a, b):
    return abs(a - b) <= NOISE * max(1.0, abs(a), abs(b))


def f32(x):
    return struct.unpack("f", struct.pack("f", x))[0]


FLOAT_ARRAYS = {"sampleLux", "sampleSunAlt", "sampleMoonAlt"}
TIME_FIELDS = ("sunset", "eect", "eent", "eeat", "bmat", "bmnt", "bmct", "sunrise",
               "spanStart", "spanEnd", "refTime", "windowStart", "windowEnd", "peakLuxTime",
               "peakMoonLuxTime", "moonMaxAltTime", "firstHll", "lastHll")


def same(field, a, b):
    if a == b:
        return True, None
    base = field.split(".")[-1]
    if field in FLOAT_ARRAYS or field == "horizon.altitudeAt":
        xa, xb = a.split(","), b.split(",")
        if len(xa) != len(xb):
            return False, "length %d vs %d" % (len(xa), len(xb))
        worst, count, real = 0.0, 0, 0
        for p, q in zip(xa, xb):
            fp, fq = float(p), float(q)
            if field in FLOAT_ARRAYS:
                fp, fq = f32(fp), f32(fq)
            if fp != fq and not (fp != fp and fq != fq):
                count += 1
                worst = max(worst, abs(fp - fq))
                if field in FLOAT_ARRAYS or not noise(fp, fq):
                    real += 1
        if count == 0:
            return True, None
        if real == 0:
            return "noise", worst
        return False, "%d of %d samples differ, worst %.3g" % (count, len(xa), worst)
    if field in ("sampleHll", "sampleMoonVisible"):
        if len(a) != len(b):
            return False, "length %d vs %d" % (len(a), len(b))
        idx = [i for i, (p, q) in enumerate(zip(a, b)) if p != q]
        return False, "%d of %d samples differ (first at sample %d)" % (len(idx), len(a), idx[0])
    na, nb = num(a), num(b)
    if na is not None and nb is not None:
        if na == nb or (na != na and nb != nb):
            return True, None
        d = nb - na
        if "." in a + b or "E" in a + b:
            if noise(na, nb):
                return "noise", abs(d) / max(1.0, abs(na), abs(nb))
        if base in ("time", "start", "end") or field in TIME_FIELDS or base in TIME_FIELDS:
            return False, "C# %+.1f s" % (d / 1000.0)
        return False, "C# %+.6g" % d
    return False, None


def iso(v):
    try:
        t = int(v)
    except ValueError:
        return v
    if abs(t) < 10**11:
        return v
    return datetime.datetime.fromtimestamp(t / 1000, datetime.timezone.utc).strftime(
        "%Y-%m-%d %H:%M:%SZ")


def main():
    ja, cs = load(sys.argv[1]), load(sys.argv[2])
    out = open(sys.argv[3], "w", encoding="utf-8")
    keys = list(ja.keys()) + [k for k in cs.keys() if k not in ja]
    cases = collections.OrderedDict()
    for i, k in keys:
        cases.setdefault(i.split("/")[0], set()).add(i)
    total = equal = 0
    noisy = collections.OrderedDict()  # field -> (count, worst relative difference)
    diffs = collections.OrderedDict()  # field -> list of (id, java, csharp, note)
    for k in keys:
        a, b = ja.get(k), cs.get(k)
        total += 1
        if a is None or b is None:
            diffs.setdefault(k[1], []).append((k[0], a or "(missing)", b or "(missing)", None))
            continue
        ok, note = same(k[1], a, b)
        if ok == "noise":
            c, worst = noisy.get(k[1], (0, 0.0))
            noisy[k[1]] = (c + 1, max(worst, note))
        elif ok:
            equal += 1
        else:
            diffs.setdefault(k[1], []).append((k[0], a, b, note))
    differing_ids = sorted({d[0] for v in diffs.values() for d in v})

    w = out.write
    w("# Illum parity: Android (Java) core vs WinTAK (C#) core\n\n")
    w("| Group | Items |\n|---|---|\n")
    for g, ids in cases.items():
        w("| %s | %d |\n" % (g, len(ids)))
    nnoise = sum(c for c, _ in noisy.values())
    w("\n%d values compared: %d identical, %d floating-point noise, %d differ (in %d items).\n\n" % (
        total, equal, nnoise, total - equal - nnoise, len(differing_ids)))
    if noisy:
        w("## Floating-point noise\n\nDoubles that differ only in their last bits (relative "
          "difference at most %g). None of these changes a time, a rating or any text.\n\n"
          "| Field | Values | Worst |\n|---|---|---|\n" % NOISE)
        for field, (c, worst) in noisy.items():
            w("| `%s` | %d | %.2g |\n" % (field, c, worst))
        w("\n")
    if not diffs:
        w("No differences.\n")
        return
    w("## Differences by field\n\n| Field | Items | Example |\n|---|---|---|\n")
    for field, lst in diffs.items():
        ex = lst[0]
        w("| `%s` | %d | %s |\n" % (field, len(lst), ex[0]))
    w("\n## Items with differences\n\n")
    for i in differing_ids:
        w("- %s\n" % i)
    w("\n## Every difference\n")
    for field, lst in diffs.items():
        w("\n### `%s`\n\n" % field)
        for i, a, b, note in lst:
            if len(a) > 160 or len(b) > 160:
                w("- %s: %s\n" % (i, note or "long values differ"))
            else:
                if field.endswith(("time", "start", "end")) or field.split(".")[-1] in TIME_FIELDS \
                        or field in TIME_FIELDS:
                    a, b = iso(a), iso(b)
                w("- %s\n  - Java: `%s`\n  - C#:   `%s`%s\n" % (
                    i, a, b, ("\n  - " + note) if note else ""))
    sys.stderr.write("%d values: %d identical, %d noise, %d differ in %d items\n" % (
        total, equal, nnoise, total - equal - nnoise, len(differing_ids)))


main()
