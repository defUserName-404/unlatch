"""Installs new releases of Unlatch for Linux from GitHub.

Only a file signed with the release key is installed, so a changed download or a stolen GitHub account is not
enough to run anything here. No D-Bus or GTK, so all of it is tested.
"""

import contextlib
import fcntl
import http.client
import io
import os
import subprocess
import tarfile
import tempfile
import urllib.request

import unlatch_core as core
import unlatch_p256 as p256

URL = "https://github.com/defUserName-404/unlatch/releases/latest/download"
# The public half of ~/.unlatch-release/linux.pem, with which scripts/release.sh signs.
PUBLIC_KEY = (
    "040279e683035779dba636cbe98d52b4b408c1dbca9185adfd7b449b252dc3025e"
    "4f7f7e098e629f530f848c2c803835a4b4d20ac4e7fcab1b1558e887f3e04b9f"
)
ARCHIVE = "Unlatch-linux.tar.gz"
FOLDER = "unlatch-linux"  # What the archive holds everything in.
MAX_BYTES = 10_000_000

EVERY_SECONDS = 6 * 3600
RETRY_SECONDS = 600  # After a failed download. For example, no network yet after logging in.

# How update() can end. A failure is a Problem instead.
UP_TO_DATE, INSTALLED, DEVELOPMENT, BUSY = "up-to-date", "installed", "development", "busy"
WAITING = "waiting"  # The screen was locked after the download. Installs after the next unlock.


class Problem(Exception):
    """Why there was no update, in words for the user."""


class DownloadFailed(Problem):
    """Worth another try soon."""


class Schedule:
    """When the service looks for an update by itself."""

    def __init__(self, clock):
        self._clock = clock
        self._next = clock()
        self._phone_seen = None

    def due(self):
        return self._next is not None and self._clock() >= self._next

    def started(self):
        self._next = self._clock() + EVERY_SECONDS

    def finished(self, outcome):
        """[outcome] is what update() returned, or the Problem it raised."""
        if outcome == DEVELOPMENT:
            self._next = None
        elif outcome == WAITING:
            self._next = self._clock()
        elif isinstance(outcome, DownloadFailed) or outcome == BUSY:
            self._next = self._clock() + RETRY_SECONDS

    def phone_has(self, phone, current):
        """A newer phone app means there is a release to get. Once per version, so a phone cannot keep this busy."""
        mine = core.parse_version(current or "")
        if mine is None or core.is_development(mine) or phone <= mine or phone == self._phone_seen:
            return
        self._phone_seen = phone
        self._next = self._clock()


def fetch(name):
    try:
        with urllib.request.urlopen(f"{URL}/{name}", timeout=60) as response:
            data = response.read(MAX_BYTES + 1)
    except (OSError, http.client.HTTPException) as error:
        raise DownloadFailed(f"GitHub did not send {name}.") from error
    if len(data) > MAX_BYTES:
        raise Problem(f"{name} is too large.")
    return data


def signed(data, signature, public=PUBLIC_KEY):
    return p256.verify(public, data, signature.hex())


def unpack(data, folder):
    """The files of the archive into [folder]. Refuses anything but plain files, so nothing lands elsewhere."""
    try:
        with tarfile.open(fileobj=io.BytesIO(data), mode="r:gz") as archive:
            for member in archive:
                if member.isdir() and member.name == FOLDER:
                    continue
                parent, _, name = member.name.partition("/")
                if parent != FOLDER or not member.isfile() or name in ("", ".", "..") or "/" in name:
                    raise Problem("The download holds something unexpected.")
                with archive.extractfile(member) as source, open(os.path.join(folder, name), "wb") as target:
                    target.write(source.read(MAX_BYTES))
    except (tarfile.TarError, EOFError) as error:
        raise Problem("The download is damaged.") from error


def install(folder):
    result = subprocess.run(
        ["/bin/sh", os.path.join(folder, "install.sh"), "--update"],
        stdin=subprocess.DEVNULL, capture_output=True, text=True, timeout=300,
    )
    if result.returncode:
        raise Problem(result.stderr.strip() or "The installer failed.")


def restart():
    """Makes the service run what is installed now. Ends the caller, if that is the service."""
    subprocess.run(["systemctl", "--user", "--no-block", "restart", "unlatch.service"], check=False)


@contextlib.contextmanager
def _alone(path):
    """True if no other process is updating right now. The service and the window both can."""
    os.makedirs(os.path.dirname(path), mode=0o700, exist_ok=True)
    with open(path, "w") as file:
        try:
            fcntl.flock(file, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except OSError:
            yield False
            return
        yield True


def update(current, lock, fetch=fetch, install=install, may_install=lambda: True, found=lambda version: None, public=PUBLIC_KEY):
    """Installs the newest release if it is newer than [current]. Returns how it ended, or raises a Problem."""
    mine = core.parse_version(current or "")
    if mine is None or core.is_development(mine):
        return DEVELOPMENT
    try:
        with _alone(lock) as alone:
            if not alone:
                return BUSY
            newest = core.parse_version(fetch("version.txt").decode("utf-8", "replace"))
            if newest is None:
                raise Problem("GitHub sent something unexpected.")
            if newest <= mine:
                return UP_TO_DATE
            found(".".join(map(str, newest)))
            archive = fetch(ARCHIVE)
            if not signed(archive, fetch(f"{ARCHIVE}.sig"), public):
                raise Problem("The download is not signed by the maker of Unlatch.")
            with tempfile.TemporaryDirectory() as folder:
                unpack(archive, folder)
                # The signature covers this, so an older release cannot be passed off as a newer one.
                try:
                    with open(os.path.join(folder, "VERSION")) as file:
                        inside = core.parse_version(file.read())
                except (OSError, ValueError):
                    inside = None
                if inside != newest:
                    raise Problem("The download is a different version.")
                if not may_install():
                    return WAITING
                install(folder)
            return INSTALLED
    except (OSError, subprocess.SubprocessError) as error:
        raise Problem(f"Could not install: {error}") from error
