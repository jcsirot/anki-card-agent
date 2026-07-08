#!/usr/bin/env python3
"""Generate src/main/resources/jmdict.csv from a JMdict XML file (.xml or .gz)."""

from __future__ import annotations

import argparse
import gzip
import io
from pathlib import Path
import xml.etree.ElementTree as ET


XML_LANG = "{http://www.w3.org/XML/1998/namespace}lang"


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Generate jmdict.csv from JMdict XML (.xml or .gz)."
    )
    parser.add_argument(
        "input",
        type=Path,
        help="Path to JMdict XML source (.xml or .gz).",
    )
    parser.add_argument(
        "output",
        type=Path,
        nargs="?",
        default=Path("src/main/resources/jmdict.csv"),
        help="Output CSV path (default: src/main/resources/jmdict.csv).",
    )
    return parser.parse_args()


def open_xml(path: Path) -> io.TextIOBase:
    if path.suffix == ".gz":
        return gzip.open(path, mode="rt", encoding="utf-8")
    return path.open(mode="rt", encoding="utf-8")


def clean_value(value: str) -> str:
    # JMDictService uses "|" as column separator and ";" as list separator.
    return value.replace("|", "¦").replace(";", ",").strip()


def dedupe_keep_order(values: list[str]) -> list[str]:
    seen: set[str] = set()
    out: list[str] = []
    for value in values:
        if value and value not in seen:
            seen.add(value)
            out.append(value)
    return out


def english_glosses(entry: ET.Element) -> list[str]:
    glosses: list[str] = []
    fallback: list[str] = []

    for sense in entry.findall("sense"):
        for gloss in sense.findall("gloss"):
            text = (gloss.text or "").strip()
            if not text:
                continue
            cleaned = clean_value(text)
            if not cleaned:
                continue
            fallback.append(cleaned)
            lang = gloss.get(XML_LANG)
            if lang is None or lang == "eng":
                glosses.append(cleaned)

    return dedupe_keep_order(glosses if glosses else fallback)


def parse_entries(xml_path: Path) -> list[str]:
    with open_xml(xml_path) as stream:
        root = ET.parse(stream).getroot()

    rows: list[str] = []
    for entry in root.findall("entry"):
        ent_seq = (entry.findtext("ent_seq") or "").strip()
        if not ent_seq:
            continue

        readings = dedupe_keep_order(
            [
                clean_value((node.text or "").strip())
                for node in entry.findall("r_ele/reb")
                if (node.text or "").strip()
            ]
        )
        if not readings:
            continue

        words = dedupe_keep_order(
            [
                clean_value((node.text or "").strip())
                for node in entry.findall("k_ele/keb")
                if (node.text or "").strip()
            ]
        )
        if not words:
            words = readings

        glosses = english_glosses(entry)
        if not glosses:
            continue

        reading_col = ";".join(readings)
        gloss_col = ";".join(glosses)

        for word in words:
            rows.append(f"{word}|{reading_col}|{gloss_col}|{ent_seq}")

    return rows


def write_csv(rows: list[str], output: Path) -> None:
    output.parent.mkdir(parents=True, exist_ok=True)
    with output.open(mode="w", encoding="utf-8", newline="\n") as handle:
        if rows:
            handle.write("\n".join(rows))
            handle.write("\n")


def main() -> None:
    args = parse_args()
    input_path = args.input.resolve()
    output_path = args.output.resolve()

    if not input_path.exists():
        raise FileNotFoundError(f"Input file not found: {input_path}")

    rows = parse_entries(input_path)
    write_csv(rows, output_path)
    print(f"Generated {len(rows)} rows -> {output_path}")


if __name__ == "__main__":
    main()
