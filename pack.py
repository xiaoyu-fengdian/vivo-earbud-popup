import zipfile, struct, zlib
def comp(d, ct):
    if ct == zipfile.ZIP_STORED: return d
    c = zlib.compressobj(9, zlib.DEFLATED, -15)
    return c.compress(d) + c.flush()
def make(entries, out, align=4):
    cd = b''
    with open(out, 'wb') as f:
        for name, data, ct, al in entries:
            nb = name.encode(); off = f.tell(); c = comp(data, ct)
            crc = zlib.crc32(data) & 0xffffffff; extra = b''
            if al:
                need = (align - ((off + 30 + len(nb)) % align)) % align
                if need and need < 4: need += align
                if need: extra = struct.pack('<HH', 0xd935, need - 4) + b'\x00' * (need - 4)
            f.write(struct.pack('<IHHHHHIIIHH', 0x04034b50, 20, 0, ct, 0, 0x21, crc,
                                len(c), len(data), len(nb), len(extra)))
            f.write(nb); f.write(extra); f.write(c)
            cd += struct.pack('<IHHHHHHIIIHHHHHII', 0x02014b50, 20, 20, 0, ct, 0, 0x21, crc,
                              len(c), len(data), len(nb), 0, 0, 0, 0, 0, off) + nb
        cds = f.tell(); f.write(cd)
        f.write(struct.pack('<IHHHHIIH', 0x06054b50, 0, 0, len(entries), len(entries), len(cd), cds, 0))
z = zipfile.ZipFile("unsigned.apk")
man = z.read("AndroidManifest.xml"); arsc = z.read("resources.arsc")
dex = open("dexout/classes.dex", "rb").read()
make([("AndroidManifest.xml", man, zipfile.ZIP_DEFLATED, False),
      ("resources.arsc", arsc, zipfile.ZIP_STORED, True),
      ("classes.dex", dex, zipfile.ZIP_DEFLATED, False)], "aligned.apk")
print("packed")
