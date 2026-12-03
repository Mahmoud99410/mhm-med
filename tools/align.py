import sys, zipfile
src, dst = sys.argv[1], sys.argv[2]
zin = zipfile.ZipFile(src)
with open(dst, 'wb') as f:
    zout = zipfile.ZipFile(f, 'w')
    for info in zin.infolist():
        data = zin.read(info.filename)
        ni = zipfile.ZipInfo(info.filename, date_time=(2008,1,1,0,0,0))
        ni.compress_type = info.compress_type
        ni.external_attr = info.external_attr
        if ni.compress_type == zipfile.ZIP_STORED:
            off = f.tell(); pad = (4 - (off + 30 + len(ni.filename.encode('utf-8'))) % 4) % 4
            ni.extra = b'\x00' * pad
        zout.writestr(ni, data)
    zout.close()
