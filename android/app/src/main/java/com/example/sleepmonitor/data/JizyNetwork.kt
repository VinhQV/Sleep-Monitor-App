package com.example.sleepmonitor.data

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import com.example.sleepmonitor.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.Proxy
import java.net.URL

class JizyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        JizyNetwork.context = applicationContext
    }
}

object JizyNetwork {
    val enabled = BuildConfig.BUILD_TYPE == "jizy"
    const val server = "http://172.20.10.7:8080"
    internal lateinit var context: Context

    @Suppress("DEPRECATION")
    fun open(url: URL): HttpURLConnection {
        if (!enabled) return url.openConnection() as HttpURLConnection
        if (url.protocol != "http" || url.host != "172.20.10.7" || url.port != 8080)
            throw IOException("Chỉ kết nối máy chủ trên Jizy")
        if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            throw IOException("Cần quyền vị trí chính xác để nhận biết Wi-Fi Jizy")
        val wifi = context.getSystemService(WifiManager::class.java).connectionInfo
        if (wifi.ssid?.removeSurrounding("\"") != "Jizy")
            throw IOException("Hãy bật Vị trí và kết nối Wi-Fi Jizy")
        val manager = context.getSystemService(ConnectivityManager::class.java)
        // Match the address of the identified Wi-Fi interface, including when mobile data is the default route.
        val address = wifi.ipAddress
        val expected = ByteArray(4) { index -> (address ushr (8 * index)).toByte() }
        val network = manager.allNetworks.firstOrNull { candidate ->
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
