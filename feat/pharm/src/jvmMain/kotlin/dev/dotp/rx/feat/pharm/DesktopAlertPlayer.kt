package dev.dotp.rx.feat.pharm

import java.awt.Color
import java.awt.GraphicsEnvironment
import java.awt.RenderingHints
import java.awt.SystemTray
import java.awt.Toolkit
import java.awt.TrayIcon
import java.awt.image.BufferedImage

/**
 * JVM / Windows desktop implementation of [AlertPlayer].
 *
 * Uses [Toolkit.beep] and [SystemTray] balloon notifications when supported, and degrades
 * silently in headless environments or when tray notifications are unavailable.
 *
 * Status: not verified on Windows host (see `IOS_TODO.md` / `docs/windows.md`).
 */
class DesktopAlertPlayer(
    private val tooltip: String = "Pharmacy",
    private val alertTitle: String = "New order",
    private val alertMessage: String = "A new order has arrived in the pharmacy inbox.",
) : AlertPlayer {

    override var isMuted: Boolean = false
    private var installedTrayIcon: TrayIcon? = null

    override fun playNewOrderAlert() {
        if (isMuted || GraphicsEnvironment.isHeadless()) return

        runCatching {
            Toolkit.getDefaultToolkit().beep()
        }

        runCatching {
            if (SystemTray.isSupported()) {
                val tray = SystemTray.getSystemTray()
                val icon = installedTrayIcon ?: createTrayIcon().also { created ->
                    tray.add(created)
                    installedTrayIcon = created
                }
                icon.displayMessage(alertTitle, alertMessage, TrayIcon.MessageType.INFO)
            }
        }
    }

    override fun stopAlert() {
        runCatching {
            val icon = installedTrayIcon
            if (icon != null && SystemTray.isSupported()) {
                SystemTray.getSystemTray().remove(icon)
            }
            installedTrayIcon = null
        }
    }

    private fun createTrayIcon(): TrayIcon {
        val image = BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB).apply {
            val g = createGraphics()
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            // Olive Moss primary tone
            g.color = Color(0x4A, 0x67, 0x41)
            g.fillOval(1, 1, 14, 14)
            g.color = Color.WHITE
            g.fillRect(7, 4, 2, 8)
            g.fillRect(4, 7, 8, 2)
            g.dispose()
        }
        return TrayIcon(image, tooltip).apply {
            isImageAutoSize = true
        }
    }
}
