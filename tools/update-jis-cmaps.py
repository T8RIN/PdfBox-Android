"""Run python3 tools/update-jis-cmaps.py /path/to/cmap-resources/Adobe-Japan1-7/CMap.

Source revision https://github.com/adobe-type-tools/cmap-resources/tree/f5cf3bca7fdfeaceb77aa82847e974f2306c20b4
The UTF-16 base is bundled with PDFBox. Keep it in sync when updating PDFBox.
"""

import re
import sys
from pathlib import Path

ASSETS = Path(__file__).resolve().parents[1] / "library/src/main/assets/com/tom_roush/fontbox/resources/cmap"
FAMILIES = (
    "UniJIS-UTF8", "UniJIS-UTF32",
    "UniJIS2004-UTF8", "UniJIS2004-UTF16", "UniJIS2004-UTF32",
    "UniJISX0213-UTF32", "UniJISX02132004-UTF32",
)


def mappings(source):
    result = {}
    for count, kind, body in re.findall(r"(\d+) begincid(char|range)\n(.*?)endcid\2", source, re.S):
        lines = body.splitlines()
        if len(lines) != int(count):
            raise ValueError("Unexpected CID block size")
        for line in lines:
            fields = line.split()
            start = fields[0].strip("<>")
            first = int(start, 16)
            last = int(fields[1].strip("<>"), 16) if kind == "range" else first
            for code in range(first, last + 1):
                result[f"{code:0{len(start)}x}"] = int(fields[-1]) + code - first
    if not result:
        raise ValueError("No CID mappings")
    return result


def compact(source, base):
    original = base.read_text()
    ranges = re.compile(r"begincodespacerange(.*?)endnotdefrange", re.S)
    if ranges.search(original)[1].split() != ranges.search(source)[1].split():
        raise ValueError(f"Code space differs from {base.name}")
    inherited = mappings(original)
    current = mappings(source)
    if inherited.keys() - current.keys():
        raise ValueError(f"Cannot inherit all codes from {base.name}")
    changes = sorted((k, v) for k, v in current.items() if inherited.get(k) != v)

    header = source.split("/WMode 0 def\n")[0]
    header = header.replace("%%IncludeResource: ProcSet (CIDInit)",
                            f"%%DocumentNeededResources: CMap ({base.name})\n"
                            "%%IncludeResource: ProcSet (CIDInit)\n"
                            f"%%IncludeResource: CMap ({base.name})")
    header = header.replace("%%EndComments", "%%Comment: Adobe-Japan1-7, expressed as a usecmap plus CID overrides.\n%%EndComments")
    header = header.replace("begincmap\n", f"begincmap\n\n/{base.name} usecmap\n")
    parts = [header, "/WMode 0 def\n\n"]
    for i in range(0, len(changes), 100):
        block = changes[i:i + 100]
        parts.append(f"{len(block)} begincidchar\n")
        parts.extend(f"<{code}> {cid}\n" for code, cid in block)
        parts.append("endcidchar\n\n")
    parts.extend(["endcmap\n", source.split("endcmap\n")[1]])
    return "".join(parts)


def update(directory):
    for family in FAMILIES:
        for mode in ("H", "V"):
            name = f"{family}-{mode}"
            source = (directory / name).read_text()
            if mode == "H" and not family.startswith("UniJIS-"):
                source = compact(source, ASSETS / ("UniJIS-" + name.split("-", 1)[1]))
            lines = (line.rstrip() for line in source.splitlines())
            (ASSETS / name).write_bytes(("\n".join(lines).rstrip() + "\n").encode())


if __name__ == "__main__":
    update(Path(sys.argv[1]))
