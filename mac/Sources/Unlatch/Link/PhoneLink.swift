import Foundation
import UnlatchCore
import IOBluetooth
import os

/// Waits for the phone app to connect, over the existing Bluetooth pairing.
///
/// The phone calls the Mac, not the other way round: macOS 27 answers service lookups from a saved
/// list that it does not refresh while the phone is connected, so the Mac cannot find the app.
final class PhoneLink: NSObject, IOBluetoothRFCOMMChannelDelegate {
    private static let service: [UInt8] = [
        0xB4, 0x4E, 0x88, 0xF0, 0x5B, 0x36, 0x46, 0xDE, 0xA6, 0x41, 0xAF, 0x11, 0xD3, 0x08, 0x66, 0x08,
    ]
    private let log = Logger(subsystem: "com.defusername.unlatch.mac", category: "link")

    private var record: IOBluetoothSDPServiceRecord?
    private var openNotification: IOBluetoothUserNotification?
    private var channel: IOBluetoothRFCOMMChannel?
    private var buffer = LineBuffer()

    private static let phoneKey = "phoneAddress"
    private static let restartsKey = "stuckRestarts"

    private var stuck = StuckLink()
    private var phone = UserDefaults.standard.string(forKey: PhoneLink.phoneKey).flatMap { IOBluetoothDevice(addressString: $0) }
    private var restarts = UserDefaults.standard.data(forKey: PhoneLink.restartsKey)
        .flatMap { try? JSONDecoder().decode(StuckLink.Restarts.self, from: $0) } ?? StuckLink.Restarts()

    private(set) var isOpen = false
    var onOpen: () -> Void = {}
    var onLine: (String) -> Void = { _ in }

    static var bluetoothIsOn: Bool {
        IOBluetoothHostController.default()?.powerState == kBluetoothHCIPowerStateON
    }

    /// Call regularly. Turning Bluetooth off drops the listener, so it is set up again afterwards.
    /// Never offer it more often than that: macOS 27 has room for about 15 offers and frees none of
    /// them until Bluetooth restarts.
    func keepListening() {
        guard Self.bluetoothIsOn else {
            if record != nil { stopListening() }
            return
        }
        if record == nil { startListening() }
    }

    /// Call regularly. True if macOS seems to keep the phone's calls, and the app should start again.
    func isStuck() -> Bool {
        let connected = record != nil && phone?.isConnected() == true
        let now = ProcessInfo.processInfo.systemUptime
        guard stuck.shouldRestart(phoneConnected: connected, linkOpen: isOpen, now: now, restarts: &restarts) else { return false }
        saveRestarts()
        log.notice("The phone is connected but has not called. Starting again")
        return true
    }

    private func saveRestarts() {
        UserDefaults.standard.set(try? JSONEncoder().encode(restarts), forKey: Self.restartsKey)
    }

    func send(_ line: String) {
        guard isOpen, let channel else { return }
        var bytes = Array((line + "\n").utf8)
        if channel.writeSync(&bytes, length: UInt16(bytes.count)) != kIOReturnSuccess { channel.close() }
    }

    private func startListening() {
        // A new channel each time. If the phone called while this app was not running, macOS keeps that
        // call, and then passes on no later calls to whoever uses the same channel. The phone looks the
        // channel up on every call.
        let wanted = Int.random(in: 6...30)
        let rfcomm: [Any] = [
            IOBluetoothSDPUUID(uuid16: 0x0003) as Any,
            ["DataElementType": 1, "DataElementSize": 1, "DataElementValue": wanted], // macOS may pick another
        ]
        let description: [String: Any] = [
            "0001 - ServiceClassIDList": [IOBluetoothSDPUUID(bytes: Self.service, length: 16) as Any],
            "0004 - ProtocolDescriptorList": [[IOBluetoothSDPUUID(uuid16: 0x0100) as Any], rfcomm],
            "0005 - BrowseGroupList": [IOBluetoothSDPUUID(uuid16: 0x1002) as Any],
            "0100 - ServiceName*": "Unlatch",
        ]
        var id: BluetoothRFCOMMChannelID = 0
        guard let new = IOBluetoothSDPServiceRecord.publishedServiceRecord(with: description),
              new.getRFCOMMChannelID(&id) == kIOReturnSuccess
        else {
            log.error("Could not offer the service to the phone")
            return
        }
        record = new
        openNotification = IOBluetoothRFCOMMChannel.register(
            forChannelOpenNotifications: self, selector: #selector(phoneCalled), withChannelID: id,
            direction: kIOBluetoothUserNotificationChannelDirectionIncoming)
        log.notice("Waiting for the phone on channel \(id)")
    }

    /// Also call before quitting: macOS refuses calls to a service whose app vanished without this.
    func stopListening() {
        channel?.close()
        openNotification?.unregister()
        openNotification = nil
        record?.remove()
        record = nil
        drop()
    }

    private func drop() {
        isOpen = false
        channel = nil
    }

    @objc private func phoneCalled(_: IOBluetoothUserNotification, channel new: IOBluetoothRFCOMMChannel) {
        guard new.getDevice()?.isPaired() == true else {
            log.notice("Refused a device that is not paired")
            new.close()
            return
        }
        phone = new.getDevice()
        UserDefaults.standard.set(phone?.addressString, forKey: Self.phoneKey)
        restarts.phoneCalled()
        saveRestarts()
        channel?.close() // Only one phone; the newest call replaces a dead one.
        channel = new
        buffer = LineBuffer()
        isOpen = new.isOpen()
        new.setDelegate(self)
        log.notice("Phone called, open: \(self.isOpen)")
        if isOpen { onOpen() }
    }

    func rfcommChannelOpenComplete(_ rfcommChannel: IOBluetoothRFCOMMChannel!, status error: IOReturn) {
        guard rfcommChannel == channel, !isOpen, error == kIOReturnSuccess else { return }
        isOpen = true
        log.notice("Link open")
        onOpen()
    }

    func rfcommChannelData(_ rfcommChannel: IOBluetoothRFCOMMChannel!, data: UnsafeMutableRawPointer!, length: Int) {
        guard rfcommChannel == channel else { return }
        for line in buffer.append(Data(bytes: data, count: length)) { onLine(line) }
    }

    func rfcommChannelClosed(_ rfcommChannel: IOBluetoothRFCOMMChannel!) {
        guard rfcommChannel == channel else { return }
        log.notice("Link closed")
        drop()
    }
}
