#!/usr/bin/env python3
"""Validate watchface.xml against Google's published WFF XSD (github.com/google/watchface).
The schema uses XSD 1.1, so this uses the `xmlschema` package (pip install xmlschema).
Usage: python3 tools/validate.py <path-to-google-watchface-repo> [version]"""
import sys
import xmlschema
repo, ver = sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else '2'
schema = xmlschema.XMLSchema11(f'{repo}/third_party/wff/specification/documents/{ver}/watchface.xsd')
errors = list(schema.iter_errors('watchface/src/main/res/raw/watchface.xml'))
if not errors:
    print(f'VALID against WFF v{ver}')
for e in errors[:15]:
    print('-', e.reason, '| at', e.path)
sys.exit(1 if errors else 0)
