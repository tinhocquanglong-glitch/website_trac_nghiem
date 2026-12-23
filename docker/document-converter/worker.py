import fcntl
import os
import re
import shutil
import signal
import subprocess
import tempfile
import time
from pathlib import Path


SPOOL = Path(os.environ.get("DOCUMENT_CONVERSION_SPOOL", "/spool"))
JOB_NAME = re.compile(r"[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}_[0-9]+")
FORMATS = ("doc", "docx", "ppt", "pptx")
MACRO_SETTINGS = """<?xml version="1.0" encoding="UTF-8"?>
<oor:items xmlns:oor="http://openoffice.org/2001/registry" xmlns:xs="http://www.w3.org/2001/XMLSchema">
  <item oor:path="/org.openoffice.Office.Common/Security/Scripting">
    <prop oor:name="MacroSecurityLevel" oor:op="fuse"><value>3</value></prop>
    <prop oor:name="DisableMacrosExecution" oor:op="fuse"><value>true</value></prop>
  </item>
  <item oor:path="/org.openoffice.Office.Writer/Content/Update">
    <prop oor:name="Link" oor:op="fuse"><value>0</value></prop>
  </item>
</oor:items>
"""


def convert(source, result):
    with tempfile.TemporaryDirectory(prefix="document-") as directory:
        work = Path(directory)
        profile = work / "profile"
        (profile / "user").mkdir(parents=True)
        (profile / "user" / "registrymodifications.xcu").write_text(MACRO_SETTINGS, encoding="utf-8")
        # Keep LibreOffice's input and output in its temporary directory.
        local_input = work / source.name
        shutil.copyfile(source, local_input)
        command = [
            "soffice", f"-env:UserInstallation={profile.as_uri()}", "--headless", "--nologo", "--norestore",
            "--convert-to", "pdf", "--outdir", str(work), str(local_input),
        ]
        process = subprocess.Popen(command, stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL,
                                   stderr=subprocess.DEVNULL, start_new_session=True)
        try:
            exit_code = process.wait(timeout=90)
        except subprocess.TimeoutExpired:
            os.killpg(process.pid, signal.SIGKILL)
            process.wait()
            raise
        pdf = local_input.with_suffix(".pdf")
        if exit_code or not pdf.is_file() or not pdf.stat().st_size:
            raise ValueError("No PDF was produced")
        partial = result.with_suffix(".part")
        shutil.copyfile(pdf, partial)
        partial.replace(result)


def process_job(job):
    result = job / "preview.pdf"
    failure = job / "failed"
    if result.exists() or failure.exists():
        return
    for extension in FORMATS:
        source = job / f"input.{extension}"
        try:
            with source.open("rb") as request:
                fcntl.flock(request, fcntl.LOCK_EX | fcntl.LOCK_NB)
                if not result.exists() and not failure.exists():
                    try:
                        convert(source, result)
                    except (OSError, ValueError, subprocess.TimeoutExpired) as error:
                        if job.exists():
                            failure.touch()
                            print(f"Conversion failed for {job.name}: {type(error).__name__}")
                return
        except FileNotFoundError:
            continue
        except BlockingIOError:
            return


def main():
    while True:
        for job in sorted(SPOOL.iterdir(), key=lambda item: item.name):
            if not JOB_NAME.fullmatch(job.name) or not job.is_dir():
                continue
            try:
                process_job(job)
            except OSError as error:
                print(f"Cannot access conversion job {job.name}: {type(error).__name__}")
        time.sleep(2)


if __name__ == "__main__":
    main()
