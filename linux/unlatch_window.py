"""The window of Unlatch for Linux: shows the link code, and whether the phone is connected.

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
        self.picture = Gtk.Picture(can_shrink=False, halign=Gtk.Align.CENTER, margin_top=12)
        self.picture.set_alternative_text("QR code of the link code")
        box.append(self.picture)
        self.code = self.text(box, "title-3", "monospace")
        self.text(box, "dim-label").set_text("Scan this with Unlatch on your phone, or type it. Keep it secret.")
        button = Gtk.Button(label="Make a new code…", halign=Gtk.Align.CENTER, margin_top=12)
        button.connect("clicked", self.ask_for_new_code)
        box.append(button)
        self.set_child(box)
        self.show_code(unlatch.ensure_code())

        self.service = Gio.DBusProxy.new_for_bus_sync(
            Gio.BusType.SESSION, Gio.DBusProxyFlags.DO_NOT_AUTO_START, None,
            unlatch.STATUS_NAME, unlatch.STATUS_PATH, unlatch.STATUS_NAME, None,
        )
        self.service.connect("g-properties-changed", self.show_state)
        self.service.connect("notify::g-name-owner", self.show_state)
        self.show_state()

    @staticmethod
    def text(box, *styles):
        label = Gtk.Label(wrap=True, justify=Gtk.Justification.CENTER, max_width_chars=36)
        for style in styles:
            label.add_css_class(style)
        box.append(label)
        return label

    def show_state(self, *_):
        state = self.service.get_cached_property("State") if self.service.get_name_owner() else None
        title, detail = STATES.get(state.unpack() if state else None, STATES[None])
        self.state.set_text(title)
        self.detail.set_text(detail)

    def show_code(self, code):
        size, pixels = core.qr_pixels(core.qr_text(code))
        texture = Gdk.MemoryTexture.new(size, size, Gdk.MemoryFormat.R8G8B8, GLib.Bytes.new(pixels), size * 3)
        self.picture.set_paintable(texture)
        self.code.set_text(core.grouped(code))

    def ask_for_new_code(self, _button):
        question = Gtk.MessageDialog(
            transient_for=self, modal=True, buttons=Gtk.ButtonsType.CANCEL, text="Make a new link code?",
            secondary_text="Your phone cannot unlock this computer until you link it again.",
        )
        question.add_button("Make a new code", Gtk.ResponseType.ACCEPT)
        question.connect("response", self.answered)
        question.present()

    def answered(self, question, response):
        question.destroy()
        if response == Gtk.ResponseType.ACCEPT:
            self.show_code(unlatch.new_code())


def show():
    application = Gtk.Application(application_id=unlatch.APP_ID)
    # Opening it a second time brings the first window to the front.
    application.connect("activate", lambda app: (app.get_active_window() or Window(app)).present())
    application.run(None)
