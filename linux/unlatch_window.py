"""The window of Unlatch for Linux: links a phone, and shows whether it is connected.

The service in unlatch.py does the work, and keeps running when this is closed.
"""

import gi

gi.require_version("Gdk", "4.0")
gi.require_version("Gtk", "4.0")
from gi.repository import Gdk, Gio, GLib, Gtk

import unlatch
import unlatch_core as core

STATES = {
    None: ("Unlatch is not running", "Log out and in again to start it."),
    unlatch.NO_BLUETOOTH: ("Bluetooth is not ready", "Check that this computer has Bluetooth, and that it is on."),
    unlatch.WAITING: ("Waiting for your phone", "Keep it near, with Bluetooth and Unlatch turned on."),
    unlatch.CONNECTED: ("Phone connected", "Lock the screen, then unlock it from your phone."),
}


class Window(Gtk.ApplicationWindow):
    def __init__(self, application):
        super().__init__(application=application, title="Unlatch", resizable=False)
        box = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=12)
        for side in ("top", "bottom", "start", "end"):
            getattr(box, f"set_margin_{side}")(28)
        self.state = self.text(box, "title-2")
        self.detail = self.text(box, "dim-label")

        self.linking = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=12)
        self.picture = Gtk.Picture(can_shrink=False, halign=Gtk.Align.CENTER, margin_top=12)
        self.picture.set_alternative_text("QR code of the link code")
        self.linking.append(self.picture)
        self.code_text = self.text(self.linking, "title-3", "monospace")
        self.text(self.linking, "dim-label").set_text("Scan this with Unlatch on your phone, or type it. It works once.")
        self.cancel = self.button(self.linking, "Cancel", self.stop_linking)
        box.append(self.linking)

        self.linked = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=12)
        self.name = self.text(self.linked)
        self.button(self.linked, "Link a phone again…", self.start_linking)
        self.button(self.linked, "Remove this phone…", self.ask_to_remove)
        box.append(self.linked)
        self.set_child(box)

        self.service = Gio.DBusProxy.new_for_bus_sync(
            Gio.BusType.SESSION, Gio.DBusProxyFlags.DO_NOT_AUTO_START, None,
            unlatch.STATUS_NAME, unlatch.STATUS_PATH, unlatch.STATUS_NAME, None,
        )
        self.service.connect("g-properties-changed", self.show_state)
        self.service.connect("notify::g-name-owner", self.show_state)
        self.connect("close-request", self.closing)
        self.code = None  # The one on the screen.
        self.phone = unlatch.read_phone()
        if self.phone is None:
            self.start_linking()
        else:
            self.show_all()
        self.timer = GLib.timeout_add_seconds(1, self.look)

    @staticmethod
    def text(box, *styles):
        label = Gtk.Label(wrap=True, justify=Gtk.Justification.CENTER, max_width_chars=36)
        for style in styles:
            label.add_css_class(style)
        box.append(label)
        return label

    @staticmethod
    def button(box, label, action):
        button = Gtk.Button(label=label, halign=Gtk.Align.CENTER)
        button.connect("clicked", action)
        box.append(button)
        return button

    def show_state(self, *_):
        state = self.service.get_cached_property("State") if self.service.get_name_owner() else None
        title, detail = STATES.get(state.unpack() if state else None, STATES[None])
        if self.code is not None and state is not None and state.unpack() != unlatch.NO_BLUETOOTH:
            title, detail = "Link your phone", "First pair it in this computer's Bluetooth settings."
        self.state.set_text(title)
        self.detail.set_text(detail)

    def show_all(self):
        self.linking.set_visible(self.code is not None)
        self.linked.set_visible(self.code is None)
        self.cancel.set_visible(self.phone is not None)
        if self.phone is not None:
            self.name.set_text(f"Linked to {self.phone['name']}")
        self.show_state()

    def start_linking(self, *_):
        self.code = unlatch.new_code()
        size, pixels = core.qr_pixels(core.qr_text(self.code))
        texture = Gdk.MemoryTexture.new(size, size, Gdk.MemoryFormat.R8G8B8, GLib.Bytes.new(pixels), size * 3)
        self.picture.set_paintable(texture)
        self.code_text.set_text(core.grouped(self.code))
        self.show_all()

    def stop_linking(self, *_):
        self.code = None
        unlatch.forget_code()
        self.picture.set_paintable(None)
        self.code_text.set_text("")
        self.show_all()

    def look(self):
        """The service links the phone, and uses the code up."""
        if self.code is not None and unlatch.read_code() != self.code:
            phone = unlatch.read_phone()
            if phone is not None and phone != self.phone:
                self.phone = phone
                self.stop_linking()
            else:
                self.start_linking()  # Too old, so here is a new one.
        return GLib.SOURCE_CONTINUE

    def ask_to_remove(self, _button):
        question = Gtk.MessageDialog(
            transient_for=self, modal=True, buttons=Gtk.ButtonsType.CANCEL, text="Remove this phone?",
            secondary_text="It cannot unlock this computer until you link it again.",
        )
        question.add_button("Remove", Gtk.ResponseType.ACCEPT)
        question.connect("response", self.answered)
        question.present()

    def answered(self, question, response):
        question.destroy()
        if response == Gtk.ResponseType.ACCEPT:
            unlatch.remove_phone()
            self.phone = None
            self.start_linking()

    def closing(self, *_):
        GLib.source_remove(self.timer)
        if self.code is not None:
            unlatch.forget_code()
        return False


def show():
    # X11 desktops find the menu entry, and so the icon, by the program's name. Wayland uses the application's ID.
    GLib.set_prgname(unlatch.APP_ID)
    Gtk.Window.set_default_icon_name(unlatch.APP_ID)
    application = Gtk.Application(application_id=unlatch.APP_ID)
    # Opening it a second time brings the first window to the front.
    application.connect("activate", lambda app: (app.get_active_window() or Window(app)).present())
    application.run(None)
