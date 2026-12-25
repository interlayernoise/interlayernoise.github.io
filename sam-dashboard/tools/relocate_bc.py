#!/usr/bin/env python3
"""Repackage BouncyCastle (org.bouncycastle.*) as sam.bc.* and keep only the
classes the sam Dashboard TLS client needs.

Why relocate?
  Android 2.3 (Gingerbread, API 10) ships an old BouncyCastle copy inside the
  boot classpath. Any bundled org.bouncycastle.* class is shadowed by the
  system copy, so newer bcprov/bctls classes break with NoSuchFieldError etc.
  Renaming the package to sam.bc sidesteps the clash completely.

Usage:
  relocate_bc.py OUT.jar IN1.jar [IN2.jar ...]

Only classes reachable from the org.bouncycastle.tls.* layer are kept
(jsse, pqc, jcajce, jce and x509 packages are dropped, which also keeps the
APK's classes.dex small and avoids Java 8+ API references that Android 2.3
does not have).
"""
import struct
import sys
import zipfile

SRC_SLASH = b"org/bouncycastle"
DST_SLASH = b"sam/bc"
SRC_DOT = b"org.bouncycastle"
DST_DOT = b"sam.bc"

DROP_PREFIXES = (
    "org/bouncycastle/jsse/",
    "org/bouncycastle/pqc/",
    "org/bouncycastle/jcajce/",
    "org/bouncycastle/jce/",
    "org/bouncycastle/x509/",
    # JCA-based TLS crypto impl: unused (we use tls/crypto/impl/bc) and it
    # references jcajce/jce classes that are dropped above.
    "org/bouncycastle/tls/crypto/impl/jcajce/",
)


def parse_constant_pool(data):
    """Return (cp_count, list of (tag, value)) for class-file constant pool."""
    magic, _minor, _major, cp_count = struct.unpack_from(">IHHH", data, 0)
    if magic != 0xCAFEBABE:
        raise ValueError("not a class file")
    pos = 10
    cp = [None] * cp_count
    idx = 1
    while idx < cp_count:
        tag = data[pos]
        pos += 1
        if tag == 1:  # Utf8
            ln = struct.unpack_from(">H", data, pos)[0]
            cp[idx] = (1, data[pos + 2:pos + 2 + ln])
            pos += 2 + ln
        elif tag in (3, 4):  # Integer, Float
            cp[idx] = (tag, None)
            pos += 4
        elif tag in (5, 6):  # Long, Double (two slots)
            cp[idx] = (tag, None)
            pos += 8
            idx += 1
        elif tag in (7, 8, 16, 19, 20):  # Class, String, MethodType, Module, Package
            cp[idx] = (tag, struct.unpack_from(">H", data, pos)[0])
            pos += 2
        elif tag in (9, 10, 11, 12, 17, 18):  # refs, NameAndType, Dynamic, InvokeDynamic
            cp[idx] = (tag, struct.unpack_from(">HH", data, pos))
            pos += 4
        elif tag == 15:  # MethodHandle
            cp[idx] = (tag, None)
            pos += 3
        else:
            raise ValueError("unknown constant pool tag %d" % tag)
        idx += 1
    return cp_count, cp, pos


def class_refs(data):
    """All class names referenced by a class file, in 'a/b/C' slash form."""
    _count, cp, _pos = parse_constant_pool(data)
    refs = set()
    for entry in cp:
        if entry is None:
            continue
        tag, val = entry
        if tag == 7:  # CONSTANT_Class -> Utf8 index
            utf = cp[val][1].decode("utf-8", "replace")
            refs.add(utf)
        elif tag == 1:
            s = val.decode("utf-8", "replace")
            # descriptors like Lorg/bouncycastle/foo/Bar; and array types
            start = 0
            while True:
                i = s.find("L", start)
                if i < 0:
                    break
                j = s.find(";", i + 1)
                if j < 0:
                    break
                candidate = s[i + 1:j]
                if "/" in candidate and " " not in candidate:
                    refs.add(candidate)
                start = i + 1
    return refs


def relocate_class(data):
    """Rewrite org/bouncycastle and org.bouncycastle inside UTF8 constants."""
    count, cp, cp_end = parse_constant_pool(data)
    out = bytearray(data[:10])  # magic, minor, major, cp_count
    pos = 10
    idx = 1
    while idx < count:
        tag = data[pos]
        if tag == 1:
            ln = struct.unpack_from(">H", data, pos + 1)[0]
            raw = data[pos + 3:pos + 3 + ln]
            new = raw.replace(SRC_SLASH, DST_SLASH).replace(SRC_DOT, DST_DOT)
            out.append(1)
            out += struct.pack(">H", len(new))
            out += new
            pos += 3 + ln
        elif tag in (3, 4):
            out += data[pos:pos + 5]
            pos += 5
        elif tag in (5, 6):
            out += data[pos:pos + 9]
            pos += 9
            idx += 1
        elif tag in (7, 8, 16, 19, 20):
            out += data[pos:pos + 3]
            pos += 3
        elif tag in (9, 10, 11, 12, 17, 18):
            out += data[pos:pos + 5]
            pos += 5
        elif tag == 15:
            out += data[pos:pos + 4]
            pos += 4
        else:
            raise ValueError("unknown constant pool tag %d" % tag)
        idx += 1
    out += data[pos:]
    return bytes(out)


def main(argv):
    if len(argv) < 3:
        sys.stderr.write(__doc__)
        return 2
    out_path = argv[1]
    in_paths = argv[2:]

    classes = {}
    for path in in_paths:
        with zipfile.ZipFile(path) as z:
            for name in z.namelist():
                if not name.endswith(".class"):
                    continue
                cls = name[:-len(".class")]
                if cls.endswith("module-info") or cls.endswith("package-info"):
                    continue
                # skip multi-release versions and the old crypto.tls package
                # (bcprov 1.77 only ships the new org.bouncycastle.tls API)
                if name.startswith("META-INF/"):
                    continue
                if cls not in classes:
                    classes[cls] = z.read(name)

    # Reference closure starting from the whole org.bouncycastle.tls layer.
    roots = [c for c in classes if c.startswith("org/bouncycastle/tls/")]
    keep = set()
    stack = list(roots)
    while stack:
        cls = stack.pop()
        if cls in keep:
            continue
        keep.add(cls)
        data = classes.get(cls)
        if data is None:
            continue
        for ref in class_refs(data):
            if ref in classes and ref not in keep:
                stack.append(ref)

    kept = sorted(c for c in keep if not c.startswith(DROP_PREFIXES))
    dropped = sorted(c for c in classes if c not in kept)

    with zipfile.ZipFile(out_path, "w", zipfile.ZIP_DEFLATED) as zout:
        for cls in kept:
            rel = relocate_class(classes[cls])
            info = zipfile.ZipInfo(cls.replace(SRC_SLASH.decode(), DST_SLASH.decode()) + ".class",
                                   (1980, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            zout.writestr(info, rel)

    sys.stdout.write("relocate_bc: kept %d classes, dropped %d -> %s\n"
                     % (len(kept), len(dropped), out_path))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
