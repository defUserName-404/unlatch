import io
import os
import subprocess
import sys
import tarfile
import tempfile
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import unlatch_core as core
import unlatch_update as update


class VersionTest(unittest.TestCase):
    def test_reads_versions_like_the_other_apps(self):
        self.assertEqual((1, 2, 3), core.parse_version(" 1.2.3\n"))
        self.assertEqual((1, 2, 3), core.parse_version("1.2.3-test"))
        for text in ("", "1.2", "1.2.3.4", "1.x.3", "1..3", "-1.2.3", "1.2.+3"):
            self.assertIsNone(core.parse_version(text), text)

    def test_only_the_first_number_separates_apps(self):
        self.assertTrue(core.works_with((2, 0, 0), (2, 9, 9)))
        self.assertFalse(core.works_with((2, 0, 0), (3, 0, 0)))
        self.assertTrue(core.works_with((0, 0, 0), (3, 0, 0)))


class SigningKey:
    """A throwaway key, used the way scripts/release.sh uses the real one."""

    def __init__(self, folder):
        self.folder = folder
        self.key = os.path.join(folder, "key.pem")
        self.run("ecparam", "-name", "prime256v1", "-genkey", "-noout", "-out", self.key)
        self.public = self.run("ec", "-in", self.key, "-pubout", "-outform", "DER")[-65:].hex()

    def run(self, *arguments, input=None):
        return subprocess.run(["openssl", *arguments], input=input, capture_output=True, check=True).stdout

    def sign(self, data):
        return self.run("dgst", "-sha256", "-sign", self.key, input=data)


def archive(files, folder=update.FOLDER):
    out = io.BytesIO()
    with tarfile.open(fileobj=out, mode="w:gz") as tar:
        for name, text in files.items():
            info = tarfile.TarInfo(f"{folder}/{name}")
            info.size = len(text)
            tar.addfile(info, io.BytesIO(text.encode()))
    return out.getvalue()


class UpdateTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        folder = tempfile.TemporaryDirectory()
        cls.addClassCleanup(folder.cleanup)
        cls.key = SigningKey(folder.name)

    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.lock = os.path.join(folder.name, "run", "update.lock")
        self.installed = []
        self.release("1.3.0")

    def release(self, announced, inside=None):
        data = archive({"VERSION": f"{inside or announced}\n", "install.sh": "exit 0\n"})
        self.files = {"version.txt": f"{announced}\n".encode(), update.ARCHIVE: data, f"{update.ARCHIVE}.sig": self.key.sign(data)}

    def install(self, folder):
        self.installed.append(sorted(os.listdir(folder)))

    def update(self, current="1.2.0", **options):
        options = {"fetch": self.files.__getitem__, "install": self.install, "public": self.key.public, **options}
        return update.update(current, self.lock, **options)

    def assert_refused(self, words):
        with self.assertRaisesRegex(update.Problem, words):
            self.update()
        self.assertEqual([], self.installed)

    def test_installs_a_newer_signed_release(self):
        self.assertEqual(update.INSTALLED, self.update())
        self.assertEqual([["VERSION", "install.sh"]], self.installed)

    def test_never_installs_the_same_or_an_older_one(self):
        for current in ("1.3.0", "2.0.0"):
            self.assertEqual(update.UP_TO_DATE, self.update(current))
        self.assertEqual([], self.installed)

    def test_a_development_build_never_asks(self):
        for current in (None, "0.0.0"):
            self.assertEqual(update.DEVELOPMENT, self.update(current, fetch=self.fail))

    def test_refuses_a_changed_download(self):
        self.files[update.ARCHIVE] = archive({"VERSION": "1.3.0\n", "install.sh": "exit 1\n"})
        self.assert_refused("not signed")

    def test_refuses_another_key(self):
        with self.assertRaisesRegex(update.Problem, "not signed"):
            self.update(public=update.PUBLIC_KEY)

    def test_refuses_an_old_release_offered_as_new(self):
        self.release("1.3.0", inside="1.1.0")
        self.assert_refused("different version")

    def test_refuses_files_outside_its_folder(self):
        for name, folder in (("../escape", update.FOLDER), ("sub/file", update.FOLDER), ("file", "elsewhere")):
            with tempfile.TemporaryDirectory() as into, self.assertRaises(update.Problem):
                update.unpack(archive({name: "x"}, folder), into)

    def test_waits_while_the_screen_is_locked(self):
        self.assertEqual(update.WAITING, self.update(may_install=lambda: False))
        self.assertEqual([], self.installed)

    def test_only_one_at_a_time(self):
        with update._alone(self.lock):
            self.assertEqual(update.BUSY, self.update())

    def test_the_release_key_is_a_point(self):
        self.assertIsNotNone(update.p256.read_point(update.PUBLIC_KEY))


class ScheduleTest(unittest.TestCase):
    def setUp(self):
        self.now = 1000
        self.schedule = update.Schedule(lambda: self.now)

    def test_looks_at_once_then_every_six_hours(self):
        self.assertTrue(self.schedule.due())
        self.schedule.started()
        self.schedule.finished(update.UP_TO_DATE)
        self.now += update.EVERY_SECONDS - 1
        self.assertFalse(self.schedule.due())
        self.now += 1
        self.assertTrue(self.schedule.due())

    def test_tries_again_soon_only_after_a_failed_download(self):
        for problem, soon in ((update.DownloadFailed("x"), True), (update.Problem("x"), False)):
            self.schedule.started()
            self.schedule.finished(problem)
            self.now += update.RETRY_SECONDS
            self.assertEqual(soon, self.schedule.due())

    def test_after_a_wait_it_is_due_again(self):
        self.schedule.started()
        self.schedule.finished(update.WAITING)
        self.assertTrue(self.schedule.due())

    def test_a_newer_phone_counts_once(self):
        self.schedule.started()
        self.schedule.phone_has((1, 2, 0), "1.2.0")
        self.assertFalse(self.schedule.due())
        self.schedule.phone_has((1, 3, 0), "1.2.0")
        self.assertTrue(self.schedule.due())
        self.schedule.started()
        self.schedule.phone_has((1, 3, 0), "1.2.0")
        self.assertFalse(self.schedule.due())

    def test_a_development_build_stops_asking(self):
        self.schedule.finished(update.DEVELOPMENT)
        self.now += 10 * update.EVERY_SECONDS
        self.assertFalse(self.schedule.due())


if __name__ == "__main__":
    unittest.main()
