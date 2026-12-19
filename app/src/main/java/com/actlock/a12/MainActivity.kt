package com.actlock.a12

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.usb.UsbManager
import android.net.wifi.WifiManager
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var tvUsb: TextView
    private lateinit var tvHotspot: TextView
    private lateinit var tvLog: TextView
    private val APPLE_VID = 0x05AC

    private val locPerm = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startHotspot()
        else log("Location permission denied — hotspot cannot start")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        tvUsb = findViewById(R.id.tvUsb)
        tvHotspot = findViewById(R.id.tvHotspot)
        tvLog = findViewById(R.id.tvLog)

        findViewById<Button>(R.id.btnRefresh).setOnClickListener { refreshUsb() }
        findViewById<Button>(R.id.btnHotspot).setOnClickListener { requestHotspot() }
        findViewById<Button>(R.id.btnRun).setOnClickListener { runTermux("bypass") }
        findViewById<Button>(R.id.btnMdm).setOnClickListener { runTermux("mdm") }
        findViewById<Button>(R.id.btnUnlock).setOnClickListener { runTermux("unlock") }
        findViewById<Button>(R.id.btnErase).setOnClickListener { runTermux("erase") }
        refreshUsb()
    }

    private fun log(s: String) { tvLog.append("\n$s") }

    private fun refreshUsb() {
        val usb = getSystemService("usb") as UsbManager
        val appleDevices = usb.deviceList.values.filter { it.vendorId == APPLE_VID }
        if (appleDevices.isEmpty()) {
            tvUsb.text = "USB: no Apple device on OTG port"
        } else {
            val sb = StringBuilder("USB: ")
            appleDevices.forEach {
                sb.append("[VID 05AC PID %04X — %s] ".format(
                    it.productId, it.productName ?: it.deviceName))
            }
            tvUsb.text = sb.toString()
            log("iPhone/iPad detected on USB-C OTG")
        }
    }

    private fun requestHotspot() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) {
            locPerm.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        } else startHotspot()
    }

    @Suppress("DEPRECATION")
    private fun startHotspot() {
        val wifi = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
        try {
            wifi.startLocalOnlyHotspot(object : WifiManager.LocalOnlyHotspotCallback() {
                override fun onStarted(reservation: WifiManager.LocalOnlyHotspotReservation) {
                    val cfg = reservation.wifiConfiguration
                    tvHotspot.text = "Hotspot SSID: ${cfg?.SSID}\nPassword: ${cfg?.preSharedKey}\nDevice URL: http://192.168.43.1:8080"
                }
                override fun onFailed(reason: Int) { log("Hotspot failed code $reason") }
            }, null)
        } catch (e: SecurityException) { log("Hotspot error: ${e.message}") }
    }

    private fun runTermux(cmd: String) {
        val i = Intent("com.termux.RUN_COMMAND").apply {
            setClassName("com.termux", "com.termux.app.RunCommandService")
            putExtra("com.termux.RUN_COMMAND_PATH",
                "/data/data/com.termux/files/home/actlock/tools.sh")
            putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf(cmd))
            putExtra("com.termux.RUN_COMMAND_WORKDIR",
                "/data/data/com.termux/files/home/actlock")
            putExtra("com.termux.RUN_COMMAND_BACKGROUND", false)
            putExtra("com.termux.RUN_COMMAND_SESSION_ACTION", "0")
        }
        try {
            startService(i)
            log("Sent '$cmd' to Termux")
        } catch (e: Exception) {
            log("Termux not installed / RUN_COMMAND blocked: ${e.message}")
        }
    }

    companion object { private const val WIFI_SERVICE = "wifi" }
}
