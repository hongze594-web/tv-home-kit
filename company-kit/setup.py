"""Configure the company edition on one Android TV selected by its owner."""
import argparse
import base64
import hashlib
import json
import os
from pathlib import Path
import platform
import re
import shutil
import struct
import subprocess
import sys
import tempfile
import urllib.request
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parent
LOCAL = ROOT / ".local"
PACKAGE = "org.tvhomekit.company"
URI = "content://org.tvhomekit.company.plan"
ENTRIES = {"cast": "投屏", "hdmi": "HDMI", "meeting": "会议应用"}


def sha(data):
    return hashlib.sha256(data).hexdigest()


def save(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile(dir=path.parent, delete=False, mode="w", encoding="utf-8") as out:
        json.dump(value, out, ensure_ascii=False, indent=2)
    os.replace(out.name, path)


def inputs():
    req = json.loads((ROOT / "request.json").read_text("utf-8"))
    manifest = json.loads((ROOT / "kit.json").read_text("utf-8"))
    apk = ROOT / "company.apk"
    if (manifest["version"] != "0.2.0-company.1" or req["schema"] != 1 or req["edition"] != "company"
            or req["version"] != manifest["version"] or sha(apk.read_bytes()) != manifest["apk_sha256"]):
        raise ValueError("方案或 APK 版本、校验值不一致，请从体验页重新下载。")
    title, entries = req["title"], req["entries"]
    if not isinstance(title, str) or not title.strip() or len(title.encode("utf-16-le")) > 80:
        raise ValueError("会议室名称需要 1 到 40 个字符。")
    if not isinstance(entries, list) or any(x not in ENTRIES for x in entries) or len(set(entries)) != len(entries):
        raise ValueError("功能选择无法读取。")
    logo = b""
    if req["logo"] is not None:
        if req["logo"] != "logo.png":
            raise ValueError("无效 Logo 文件名。")
        logo = (ROOT / "logo.png").read_bytes()
        if (len(logo) > 6 * 1024 * 1024 or logo[:8] != b"\x89PNG\r\n\x1a\n"
                or len(logo) < 24 or not all(0 < x <= 1024 for x in struct.unpack(">II", logo[16:24]))):
            raise ValueError("方案内 Logo 格式或尺寸无效，请重新下载。")
    payload = json.dumps(dict(schema=1, title=title.strip(), entries=entries,
                              logo=base64.b64encode(logo).decode("ascii")), ensure_ascii=False,
                         separators=(",", ":")).encode("utf-8")
    return req, manifest, payload


def adb_path():
    name = "adb.exe" if os.name == "nt" else "adb"
    for candidate in (shutil.which("adb"), LOCAL / "platform-tools" / name):
        if candidate and Path(candidate).is_file():
            return str(candidate)
    return None


def checked_adb(path):
    if not path:
        return None
    found = shutil.which(path)
    if not found or "Android Debug Bridge version" not in run([found, "version"]):
        raise ValueError("ADB 路径无效。请选择官方 adb 可执行文件，或运行 prepare。")
    return found


def prepare():
    if adb_path():
        return
    host = {"Darwin": "darwin", "Windows": "windows", "Linux": "linux"}[platform.system()]
    base = "https://dl.google.com/android/repository/"
    with urllib.request.urlopen(base + "repository2-3.xml", timeout=45) as r:
        index = ET.fromstring(r.read())
    for package in index.findall("remotePackage"):
        if package.get("path") != "platform-tools":
            continue
        for archive in package.findall("archives/archive"):
            if archive.findtext("host-os") != ("macosx" if host == "darwin" else host):
                continue
            item = archive.find("complete")
            name, checksum = item.findtext("url"), item.find("checksum")
            if not re.fullmatch(r"platform-tools[_A-Za-z0-9.\-]+\.zip", name):
                continue
            LOCAL.mkdir(exist_ok=True)
            with tempfile.TemporaryDirectory(dir=LOCAL) as tmp:
                tmp = Path(tmp)
                with urllib.request.urlopen(base + name, timeout=90) as r, (tmp / "tools.zip").open("wb") as f:
                    shutil.copyfileobj(r, f)
                if hashlib.new(checksum.get("type", "sha1"), (tmp / "tools.zip").read_bytes()).hexdigest() != checksum.text:
                    raise ValueError("Android 工具下载校验失败，请重试。")
                with zipfile.ZipFile(tmp / "tools.zip") as z:
                    for entry in z.infolist():
                        path = Path(entry.filename)
                        if path.parts[0] != "platform-tools" or ".." in path.parts or path.is_absolute():
                            raise ValueError("Android 工具压缩包路径异常。")
                    z.extractall(tmp)
                name = "adb.exe" if os.name == "nt" else "adb"
                (tmp / "platform-tools" / name).chmod(0o755)
                (tmp / "platform-tools").rename(LOCAL / "platform-tools")
            return
    raise ValueError("未找到本机 Android 工具，请使用 Android 官方 Platform Tools。")


def run(argv, data=None):
    result = subprocess.run(argv, input=data, capture_output=True, timeout=120)
    output = (result.stdout + result.stderr).decode("utf-8", "replace").strip()
    if result.returncode or "Error while accessing provider" in output or "Exception occurred" in output:
        raise ValueError(output[-1400:] or "电视未响应，请检查连接。")
    return output


def target(exe, serial):
    if not serial or not re.fullmatch(r"[A-Za-z0-9._:\[\]-]+", serial) or serial.startswith("-"):
        raise ValueError("请提供电视所有者确认的单台设备标识 --serial。")
    command = [exe, "-s", serial]
    if run(command + ["get-state"]) != "device":
        raise ValueError("电视尚未授权。请在电视上确认后重试。")
    return command


def inspect(command):
    sdk = int(run(command + ["shell", "getprop", "ro.build.version.sdk"]))
    if sdk < 26:
        raise ValueError("此版本需要 Android 8.0 或更高版本。")
    output = run(command + ["shell", "pm", "list", "packages", "--user", "0", PACKAGE])
    return "package:" + PACKAGE in output.splitlines()


def installed_sha(command):
    paths = run(command + ["shell", "pm", "path", PACKAGE]).splitlines()
    if len(paths) != 1 or not paths[0].startswith("package:/"):
        raise ValueError("现有安装无法核对，请保留原应用。")
    with tempfile.TemporaryDirectory() as d:
        dest = Path(d) / "installed.apk"
        run(command + ["pull", paths[0][8:], str(dest)])
        return sha(dest.read_bytes())


def provider(command, method, digest=None, previous=None):
    args = ["shell", "content", "call", "--uri", URI, "--method", method]
    if digest:
        args += ["--arg", digest]
    if previous is not None:
        args += ["--extra", "previous:s:" + previous]
    reply = run(command + args)
    match = re.search(r"\bactive=(none|[0-9a-f]{64})(?=[},\]])", reply)
    if not match:
        raise ValueError("电视没有确认方案状态：" + reply[:400])
    return match.group(1)


def deploy(args, manifest, payload, command):
    digest = sha(payload)
    fingerprint = run(command + ["shell", "getprop", "ro.build.fingerprint"])
    identity = sha((args.serial + "\n" + fingerprint).encode())
    journal = LOCAL / ("device-" + identity + ".json")
    present = inspect(command)
    if present and installed_sha(command) != manifest["apk_sha256"]:
        raise ValueError("电视已有其他版本。已保留原配置，请按版本升级说明处理。")
    if args.action == "check":
        print("设备检查通过。", "已安装相同企业版。" if present else "将首次安装企业版。")
        return
    record = json.loads(journal.read_text("utf-8")) if journal.exists() else None
    current = provider(command, "status") if present else "none"
    if args.action == "restore":
        if not record or record["plan"] != digest or not present:
            raise ValueError("找不到这台电视和此方案的恢复记录。请使用原项目和首次连接标识；无线端口变化时请人工核对原记录。")
        if current == record["previous"]:
            print("电视已处于配置前的状态。"); return
        if current != digest or provider(command, "restore", digest) != record["previous"]:
            raise ValueError("当前方案已变化，请核对本机记录。")
        print("已恢复配置前的企业封面。")
    else:
        if current != digest:
            if record and record["plan"] != digest:
                raise ValueError("此任务文件夹已有其他方案的记录，请解压到新文件夹。")
            if not record or record.get("status") != "started" or record.get("previous") != current:
                record = {"plan": digest, "previous": current, "first_install": not present, "status": "started"}
            save(journal, record)
            if not present:
                result = run(command + ["install", str(ROOT / "company.apk")])
                if "Success" not in result or not inspect(command):
                    raise ValueError("企业版安装未成功。")
            run(command + ["shell", "-T", "content", "write", "--uri", URI + "/incoming"], data=payload)
            if provider(command, "activate", digest, current) != digest:
                raise ValueError("方案未能启用，请保留文件夹后重试。")
        if record and record["plan"] == digest:
            record["status"] = "configured"
            save(journal, record)
        print("电视已读回相同方案。")
    run(command + ["shell", "am", "start", "-W", "-n", PACKAGE + "/family.tv.CompanyActivity"])
    print("请查看电视画面，用遥控器实际试用所选入口。")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("action", choices=("info", "prepare", "devices", "check", "apply", "restore"))
    parser.add_argument("--serial")
    parser.add_argument("--adb")
    args = parser.parse_args()
    req, manifest, payload = inputs()
    exe = checked_adb(args.adb or adb_path())
    if args.action == "info":
        print(json.dumps({"会议室": req["title"], "功能": [ENTRIES[x] for x in req["entries"]],
                          "Logo": bool(req["logo"]), "APK 校验": "通过", "ADB 就绪": bool(exe)}, ensure_ascii=False))
        return
    if args.action == "prepare" and not exe:
        prepare()
        exe = checked_adb(adb_path())
    if not exe:
        raise ValueError("电脑尚无 Android 连接工具，请先运行 prepare。")
    if args.action == "prepare":
        print("Android 连接工具已就绪", exe)
    elif args.action == "devices":
        listing = run([exe, "devices", "-l"])
        print(listing)
        if not any(re.search(r"^\S+\s+device(?:\s|$)", line) for line in listing.splitlines()):
            print("还没有已授权的电视。请先在电视系统设置中打开厂商支持的调试入口。")
    else:
        deploy(args, manifest, payload, target(exe, args.serial))


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, KeyError, TypeError, subprocess.SubprocessError, zipfile.BadZipFile) as error:
        sys.exit("未完成：" + str(error))
