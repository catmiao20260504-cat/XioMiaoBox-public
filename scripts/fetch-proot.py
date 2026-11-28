import collections
import os
import re
import shutil
import subprocess
import sys
import tempfile
import urllib.request

REPO = "https://packages.termux.dev/apt/termux-main"
OUT = "app/src/main/jniLibs/arm64-v8a"
MANIFEST = "app/src/main/assets/proot-libs.txt"
PREFIX = "data/data/com.termux/files/usr"

SYSTEM_LIBS = {"libc.so", "libm.so", "libdl.so", "liblog.so", "libz.so", "libandroid.so", "libstdc++.so"}
SKIP_PKGS = {"termux-exec", "termux-tools", "termux-core", "termux-keyring", "termux-licenses", "dpkg", "apt"}

def fetch(url, dest):
    urllib.request.urlretrieve(url, dest)

def parse_packages(text):
    pk = {}
    for para in text.split("\n\n"):
        f = {}
        for line in para.split("\n"):
            if ":" in line and not line.startswith(" "):
                k, v = line.split(":", 1)
                f[k.strip()] = v.strip()
        if "Package" in f:
            pk[f["Package"]] = f
    return pk

def dep_names(depends):
    names = []
    for part in depends.split(","):
        first = part.split("|")[0].strip()
        name = re.sub(r"\s*\(.*\)", "", first).strip()
        if name:
            names.append(name)
    return names

def readelf_needed(path):
    for tool in ("readelf", "llvm-readelf"):
        try:
            out = subprocess.check_output([tool, "-d", path], text=True, stderr=subprocess.DEVNULL)
            return re.findall(r"\(NEEDED\)\s+Shared library: \[(.+?)\]", out)
        except (OSError, subprocess.CalledProcessError):
            continue
    raise RuntimeError("readelf not found")

def main():
    work = tempfile.mkdtemp()
    try:
        idx = os.path.join(work, "Packages")
        fetch(f"{REPO}/dists/stable/main/binary-aarch64/Packages", idx)
        pk = parse_packages(open(idx, encoding="utf-8", errors="replace").read())

        order, seen, q = [], set(), collections.deque(["proot"])
        while q:
            n = q.popleft()
            if n in seen or n in SKIP_PKGS or n not in pk:
                continue
            seen.add(n)
            order.append(n)
            q.extend(dep_names(pk[n].get("Depends", "")))
        print("packages:", order)

        roots = {}
        for n in order:
            d = os.path.join(work, n)
            os.makedirs(d)
            deb = os.path.join(d, "pkg.deb")
            fetch(f"{REPO}/{pk[n]['Filename']}", deb)
            subprocess.check_call(["ar", "x", "pkg.deb"], cwd=d)
            data = [x for x in os.listdir(d) if x.startswith("data.tar")][0]
            subprocess.check_call(["tar", "-xf", data], cwd=d)
            roots[n] = os.path.join(d, PREFIX)

        libindex = {}
        for n, root in roots.items():
            libdir = os.path.join(root, "lib")
            if not os.path.isdir(libdir):
                continue
            for fn in os.listdir(libdir):
                real = os.path.realpath(os.path.join(libdir, fn))
                if ".so" in fn and os.path.isfile(real):
                    libindex[fn] = real

        os.makedirs(OUT, exist_ok=True)
        os.makedirs(os.path.dirname(MANIFEST), exist_ok=True)

        proot_bin = os.path.join(roots["proot"], "bin", "proot")
        shutil.copy(proot_bin, os.path.join(OUT, "libproot.so"))
        loader = None
        for dp, _, fs in os.walk(roots["proot"]):
            if "loader" in fs:
                loader = os.path.join(dp, "loader")
                break
        if loader is None:
            raise RuntimeError("proot loader not found")
        shutil.copy(loader, os.path.join(OUT, "libproot-loader.so"))

        lines, done, todo = [], set(), collections.deque(readelf_needed(proot_bin))
        print("proot NEEDED:", list(todo))
        while todo:
            so = todo.popleft()
            if so in done or so in SYSTEM_LIBS:
                continue
            done.add(so)
            real = libindex.get(so)
            if real is None:
                print("WARNING: not found in Termux packages:", so)
                continue
            jni = re.sub(r"\.so.*$", "", so) + ".so"
            shutil.copy(real, os.path.join(OUT, jni))
            lines.append(f"{so}={jni}")
            todo.extend(readelf_needed(real))

        with open(MANIFEST, "w", encoding="utf-8") as f:
            f.write("\n".join(lines) + "\n")
        for fn in os.listdir(OUT):
            os.chmod(os.path.join(OUT, fn), 0o755)
        print("manifest:", lines)
        print(sorted(os.listdir(OUT)))
    finally:
        shutil.rmtree(work, ignore_errors=True)

if __name__ == "__main__":
    try:
        main()
    except Exception as e:
        print("fetch-proot failed:", e)
        sys.exit(1)
