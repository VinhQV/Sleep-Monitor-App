package com.example.sleepmonitor.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.Proxy
import java.net.URL

object JizyNetwork {
    internal lateinit var context: Context
        private set

    private var buildType = ""

    fun initialize(context: Context, buildType: String) {
        this.context = context.applicationContext
        this.buildType = buildType
    }

    val requiresSsid
        get() = buildType == "jizy"

    val enabled
        get() = requiresSsid || buildType == "vinh"

    val wifiName
        get() = if (requiresSsid) "Jizy" else "Vinh"

    private val host
        get() = if (requiresSsid) "172.20.10.7" else "192.168.1.33"

    val server
        get() = "http://$host:8080"

    @Suppress("DEPRECATION")
    fun open(url: URL): HttpURLConnection {
        if (!enabled) return url.openConnection() as HttpURLConnection
        if (url.protocol != "http" || url.host != host || url.port != 8080)
            throw IOException("Chỉ kết nối máy chủ trên $wifiName")
        val manager = context.getSystemService(ConnectivityManager::class.java)
        if (!requiresSsid) {
            // Chon duong Wi-Fi toi may chu Vinh trong mang noi bo.
            // Cach nay cung dung duoc tren Wi-Fi ao cua Android Studio.
            val wifiRoute =
                manager.allNetworks.firstOrNull { network ->
                    val caps = manager.getNetworkCapabilities(network)
                    caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true &&
                        !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                } ?: throw IOException("Kết nối Wi-Fi Vinh để sử dụng phòng ngủ")
            return wifiRoute.openConnection(url, Proxy.NO_PROXY) as HttpURLConnection
        }
        if (
            context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) !=
                PackageManager.PERMISSION_GRANTED
        )
            throw IOException("Cần quyền vị trí chính xác để nhận biết Wi-Fi Jizy")
        val wifi = context.getSystemService(WifiManager::class.java).connectionInfo
        if (wifi.ssid?.removeSurrounding("\"") != "Jizy")
            throw IOException("Hãy bật Vị trí và kết nối Wi-Fi Jizy")
        // Doi chieu dia chi Wi-Fi da xac dinh khi dien thoai uu tien du lieu di dong.
        val address = wifi.ipAddress
        val expected = ByteArray(4) { index -> (address ushr (8 * index)).toByte() }
        val network =
            manager.allNetworks.firstOrNull { candidate ->
                val caps = manager.getNetworkCapabilities(candidate)
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                    manager.getLinkProperties(candidate)?.linkAddresses.orEmpty().any {
                        it.address is Inet4Address && it.address.address.contentEquals(expected)
                    }
            } ?: throw IOException("Đang chờ mạng Jizy")
        return network.openConnection(url, Proxy.NO_PROXY) as HttpURLConnection
    }
}
