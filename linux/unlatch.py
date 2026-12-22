#!/usr/bin/python3
"""Unlatch for Linux: unlocks this computer when the phone app asks for it after a fingerprint.

Runs as a systemd user service, without root. Bluetooth comes from BlueZ, the lock state from logind.
"""

import json
import os
import socket
import sys
import threading
import time

import unlatch_core as core
import unlatch_update as updater

SERVICE_UUID = "b44e88f0-5b36-46de-a641-af11d3086608"
PROFILE_PATH = "/com/defusername/unlatch"
PROFILE_XML = """
<node><interface name="org.bluez.Profile1">
  <method name="Release"/>
  <method name="NewConnection">
    <arg type="o" direction="in"/><arg type="h" direction="in"/><arg type="a{sv}" direction="in"/>
  </method>
  <method name="RequestDisconnection"><arg type="o" direction="in"/></method>
</interface></node>
"""
APP_ID = "com.defusername.unlatch"

# What the service tells the window, on this user's own bus. Nothing secret, and it takes no orders.
STATUS_NAME = f"{APP_ID}.Status"
STATUS_PATH = "/com/defusername/unlatch/Status"
STATUS_XML = f'''<node><interface name="{STATUS_NAME}">
  <property name="State" type="s" access="read"/>
  <property name="Phone" type="s" access="read"/>
</interface></node>'''
NO_BLUETOOTH, WAITING, CONNECTED = "no-bluetooth", "waiting", "connected"

CONFIG_DIR = os.path.join(os.environ.get("XDG_CONFIG_HOME") or os.path.expanduser("~/.config"), "unlatch")
PHONE_FILE = os.path.join(CONFIG_DIR, "phone.json")
OLD_CODE_FILE = os.path.join(CONFIG_DIR, "link-code")  # From test versions, whose code worked forever.

# Only in memory and gone after logging out, so the code is never in a backup.
RUNTIME_DIR = os.path.join(os.environ.get("XDG_RUNTIME_DIR") or f"/run/user/{os.getuid()}", "unlatch")
CODE_FILE = os.path.join(RUNTIME_DIR, "link-code")
CODE_SECONDS = 600
UPDATE_LOCK = os.path.join(RUNTIME_DIR, "update.lock")


def log(text):
    print(text, flush=True)  # systemd puts it in the journal.


def version():
    """Written by scripts/release.sh. None for a development build."""
    try:
        with open(os.path.join(os.path.dirname(os.path.realpath(__file__)), "VERSION")) as file:
            return file.read().strip() or None
    except OSError:
        return None


def _write(path, text):
    """Into a file of its own first, so nobody ever reads half of it. Only this user can read it."""
    os.makedirs(os.path.dirname(path), mode=0o700, exist_ok=True)
    fresh = f"{path}.{os.getpid()}"
    remove(fresh)
    with os.fdopen(os.open(fresh, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), "w") as file:
        file.write(text + "\n")
    os.replace(fresh, path)


def remove(path):
    try:
        os.unlink(path)
    except FileNotFoundError:
        pass


def new_code():
    """Made by the window when it shows one. It links one phone, soon."""
    code = core.generate_code()
    _write(CODE_FILE, code)
    return code


def read_code():
    """The code on the screen, or None if there is none, or it is too old."""
    try:
        with open(CODE_FILE) as file:
            age = time.time() - os.fstat(file.fileno()).st_mtime
            code = file.read().strip()
    except OSError:
        return None
    return code if core.is_code(code) and -1 <= age <= CODE_SECONDS else None


def forget_code():
    remove(CODE_FILE)


def read_phone():
    """The linked phone: its name, address, public key and reply key. None if there is none."""
    try:
        with open(PHONE_FILE) as file:
            phone = json.load(file)
        if all(isinstance(phone[key], str) for key in ("name", "address", "public")) and len(bytes.fromhex(phone["reply"])) == 32:
            return phone
    except (OSError, ValueError, KeyError, TypeError):
        pass
    return None


def link_phone(name, address, public, reply):
    """Replaces the phone linked before. The code is used up first, so it can never link two."""
    try:
        forget_code()
        _write(PHONE_FILE, json.dumps({"name": name, "address": address, "public": public, "reply": reply.hex()}))
        return True
    except OSError as error:
        log(f"Could not save the phone: {error}")
        return False


def remove_phone():
    remove(PHONE_FILE)


def run():
    import gi

    gi.require_version("Gio", "2.0")
    from gi.repository import Gio, GLib

    LOGIND = "org.freedesktop.login1"
    PROPERTIES = "org.freedesktop.DBus.Properties"
    system = Gio.bus_get_sync(Gio.BusType.SYSTEM, None)

    def call(name, path, interface, method, arguments=None):
        return system.call_sync(name, path, interface, method, arguments, None, Gio.DBusCallFlags.NONE, 3_000, None).unpack()

    def get(name, path, interface, key):
        return call(name, path, PROPERTIES, "Get", GLib.Variant("(ss)", (interface, key)))[0]

    def session():
        """This user's desktop. A user service is not part of it, so logind has to be asked."""
        return get(LOGIND, "/org/freedesktop/login1/user/self", f"{LOGIND}.User", "Display")[1]

    def is_locked():
        """If it cannot be read, or another user is on screen, say "not locked", so nothing happens."""
        try:
            path = session()
            return all(get(LOGIND, path, f"{LOGIND}.Session", key) is True for key in ("Active", "LockedHint"))
        except GLib.Error:
            return False

    def wake_screen():
        """A help for some desktops, which differ in this. Unlocking works without it."""
        try:
            desktop = Gio.bus_get_sync(Gio.BusType.SESSION, None)
        except GLib.Error:
            return
        on = GLib.Variant("(ssv)", ("org.gnome.Mutter.DisplayConfig", "PowerSaveMode", GLib.Variant("i", 0)))
        for name, path, interface, method, arguments in (
            ("org.gnome.Mutter.DisplayConfig", "/org/gnome/Mutter/DisplayConfig", PROPERTIES, "Set", on),
            ("org.freedesktop.ScreenSaver", "/ScreenSaver", "org.freedesktop.ScreenSaver", "SimulateUserActivity", None),
        ):
            desktop.call(name, path, interface, method, arguments, None, Gio.DBusCallFlags.NO_AUTO_START, 3_000, None, None)

    def unlock():
        try:
            call(LOGIND, session(), f"{LOGIND}.Session", "Unlock")
            wake_screen()
        except GLib.Error as error:
            log(f"Could not unlock: {error.message}")

    class Status:
        """Says what is going on, for the window. Unlocking works without it."""

        def __init__(self):
            self.values = {"State": NO_BLUETOOTH, "Phone": ""}  # Phone: the version of its app.
            self.bus = None
            try:
                self.bus = Gio.bus_get_sync(Gio.BusType.SESSION, None)
                node = Gio.DBusNodeInfo.new_for_xml(STATUS_XML)
                self.bus.register_object(
                    STATUS_PATH, node.interfaces[0], None, lambda *asked: GLib.Variant("s", self.values[asked[4]]), None
                )
                Gio.bus_own_name_on_connection(self.bus, STATUS_NAME, Gio.BusNameOwnerFlags.NONE, None, None)
            except GLib.Error as error:
                log(f"The window cannot show the state: {error.message}")

        def set(self, value, name="State"):
            self.values[name] = value
            if self.bus is not None:
                changed = GLib.Variant("(sa{sv}as)", (STATUS_NAME, {name: GLib.Variant("s", value)}, []))
                self.bus.emit_signal(None, STATUS_PATH, PROPERTIES, "PropertiesChanged", changed)

    class PhoneLink:
        """Waits for the phone app to call, over the existing Bluetooth pairing. One phone at a time."""

        def __init__(self):
            self.bluez = None
            self.status = Status()
            self.socket = None
            self.watch = 0
            self.lines = core.LineBuffer()
            self.device = None  # Who is calling: name and address.
            self.flow = core.UnlockFlow(
                self.send, is_locked, unlock, self.phone_keys, read_code, self.link, time.monotonic, version()
            )
            node = Gio.DBusNodeInfo.new_for_xml(PROFILE_XML)
            system.register_object(PROFILE_PATH, node.interfaces[0], self.called, None, None)
            # Also after Bluetooth restarts, which forgets the service.
            Gio.bus_watch_name_on_connection(
                system, "org.bluez", Gio.BusNameWatcherFlags.NONE, self.bluetooth_started, self.bluetooth_stopped
            )
            system.signal_subscribe(
                LOGIND, PROPERTIES, "PropertiesChanged", None, f"{LOGIND}.Session", Gio.DBusSignalFlags.NONE, self.session_changed
            )

        def bluetooth_started(self, _bus, _name, owner):
            self.bluez = owner
            options = {
                "Name": GLib.Variant("s", "Unlatch"),
                "Role": GLib.Variant("s", "server"),
                "Channel": GLib.Variant("q", 0),  # Any free one. The phone looks it up on every call.
                "RequireAuthentication": GLib.Variant("b", True),
                "RequireAuthorization": GLib.Variant("b", False),  # The signatures decide, not a question on screen.
            }
            arguments = GLib.Variant("(osa{sv})", (PROFILE_PATH, SERVICE_UUID, options))
            system.call(
                "org.bluez", "/org/bluez", "org.bluez.ProfileManager1", "RegisterProfile",
                arguments, None, Gio.DBusCallFlags.NONE, -1, None, self.registered,
            )

        def registered(self, _bus, result):
            try:
                system.call_finish(result)
                log("Waiting for the phone")
                self.status.set(WAITING)
            except GLib.Error as error:
                log(f"Could not offer the service to the phone: {error.message}")

        def bluetooth_stopped(self, _bus, _name):
            self.bluez = None
            self.close()
            self.status.set(NO_BLUETOOTH)

        def called(self, _bus, sender, _path, _interface, method, arguments, invocation):
            if sender != self.bluez:
                invocation.return_dbus_error("org.bluez.Error.Rejected", "Only for Bluetooth")
                return
            if method == "NewConnection":
                device, index, _ = arguments.unpack()
                phone = socket.socket(fileno=invocation.get_message().get_unix_fd_list().get(index))
                caller = self.paired_device(device)
                if caller is None or not self.is_welcome(caller):
                    log("Refused a device that is not paired" if caller is None else "Refused a device that is not the linked phone")
                    phone.close()
                    invocation.return_dbus_error("org.bluez.Error.Rejected", "Not linked")
                    return
                invocation.return_value(None)
                self.open(phone, caller)
                return
            if method == "RequestDisconnection":
                self.close()
            invocation.return_value(None)

        def paired_device(self, device):
            """Its name and address, or None if it is not paired."""
            try:
                if get("org.bluez", device, "org.bluez.Device1", "Paired") is not True:
                    return None
                return tuple(str(get("org.bluez", device, "org.bluez.Device1", key)) for key in ("Alias", "Address"))
            except GLib.Error:
                return None

        @staticmethod
        def is_linked(caller):
            phone = read_phone()
            return phone is not None and phone["address"] == caller[1]

        def is_welcome(self, caller):
            """Only the linked phone, except while a code is on the screen to link another."""
            return self.is_linked(caller) or read_code() is not None

        def phone_keys(self):
            """Only while the linked phone itself is calling."""
            phone = read_phone()
            if phone is None or self.device is None or phone["address"] != self.device[1]:
                return None
            return phone["public"], bytes.fromhex(phone["reply"])

        def link(self, public, reply):
            return self.device is not None and link_phone(*self.device, public, reply)

        def open(self, phone, caller):
            self.close()  # The newest call replaces a dead one.
            phone.setblocking(False)
            self.socket = phone
            self.device = caller
            self.lines = core.LineBuffer()
            self.watch = GLib.io_add_watch(
                phone.fileno(), GLib.PRIORITY_DEFAULT, GLib.IO_IN | GLib.IO_HUP | GLib.IO_ERR, self.readable
            )
            self.status.set("", "Phone")
            log("Phone connected")
            self.status.set(CONNECTED)
            self.flow.connected()

        def close(self):
            if self.socket is None:
                return
            GLib.source_remove(self.watch)
            phone, self.socket, self.device = self.socket, None, None
            try:
                phone.shutdown(socket.SHUT_RDWR)  # BlueZ holds the connection too, so closing is not enough.
            except OSError:
                pass
            phone.close()
            log("Phone disconnected")
            self.status.set(WAITING)

        def readable(self, _fd, _condition):
            phone = self.socket
            try:
                data = phone.recv(1024)
            except BlockingIOError:
                return True
            except OSError:
                data = b""
            if not data:
                self.close()
                return False
            for line in self.lines.append(data):
                before = self.flow.phone_version
                happened = self.flow.received(line)
                if happened:
                    log(happened)
                if self.flow.phone_version != before:
                    self.status.set(".".join(map(str, self.flow.phone_version)), "Phone")
                    schedule.phone_has(self.flow.phone_version, version())
            return self.socket is phone

        def send(self, line):
            if self.socket is None:
                return
            try:
                self.socket.sendall((line + "\n").encode())
            except OSError:
                GLib.idle_add(self.close)  # Not here: the caller may be reading from it.

        def session_changed(self, *_):
            if self.socket is None:
                return
            if self.is_welcome(self.device):
                self.flow.report_state()
            else:
                self.close()  # It did not link, or was removed. When this computer is locked is not its business.

    schedule = updater.Schedule(time.time)
    checking = False

    def check_for_update():
        """Never while locked, so an update does not get in the way of an unlock."""
        nonlocal checking
        if not checking and schedule.due() and not is_locked():
            checking = True
            schedule.started()
            threading.Thread(target=look_for_update).start()  # A download must not hold up an unlock.
        return GLib.SOURCE_CONTINUE

    def look_for_update():
        nonlocal checking
        outcome = None
        try:
            outcome = updater.update(
                version(), UPDATE_LOCK, may_install=lambda: not is_locked(), found=lambda new: log(f"Found Unlatch {new}")
            )
            if outcome == updater.INSTALLED:
                log("Installed the update. Starting again")
                updater.restart()
        except updater.Problem as problem:
            outcome = problem
            log(f"Could not update: {problem}")
        finally:
            schedule.finished(outcome)
            checking = False

    remove(OLD_CODE_FILE)
    link = PhoneLink()
    check_for_update()
    GLib.timeout_add_seconds(30, check_for_update)
    try:
        GLib.MainLoop().run()
    finally:
        link.close()


def main(arguments):
    if not arguments:
        import unlatch_window

        unlatch_window.show()
    elif arguments == ["run"]:
        run()
    elif arguments == ["version"]:
        print(version() or "development build")
    else:
        sys.exit("usage: unlatch.py           open the window\n       unlatch.py run       be the service\n       unlatch.py version")


if __name__ == "__main__":
    main(sys.argv[1:])
