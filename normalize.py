"""Reproducible zip metadata, before APK alignment and signing."""
import zipfile,os,sys,pathlib,stat
date=(2026,1,1,0,0,0)
def append(out,name,data,mode,comp):
    item=zipfile.ZipInfo(name,date)
    item.create_system=3
    item.external_attr=mode<<16
    out.writestr(item,data,compress_type=comp,compresslevel=6)
src=pathlib.Path(sys.argv[1])
if src.is_dir():
    with zipfile.ZipFile(sys.argv[2],"w") as out:
        for path in sorted(src.rglob("*")):
            if path.is_file():
                mode=0o755 if path.stat().st_mode&0o111 else 0o644
                append(out,path.relative_to(src.parent).as_posix(),path.read_bytes(),stat.S_IFREG|mode,zipfile.ZIP_DEFLATED)
else:
    with zipfile.ZipFile(src) as old,zipfile.ZipFile(str(src)+".new","w") as out:
        for name in sorted(old.namelist()):
            if not name.endswith("/"):append(out,name,old.read(name),stat.S_IFREG|0o644,old.getinfo(name).compress_type)
    os.replace(str(src)+".new",src)
