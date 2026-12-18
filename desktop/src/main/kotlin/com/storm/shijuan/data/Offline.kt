package com.storm.shijuan.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.net.NetworkInterface

object Offline {
    private val _online = MutableStateFlow(true)
    val online: StateFlow<Boolean> = _online

    @Volatile
    private var started = false

    fun init(ctx: Context) {
        if (started) return
        started = true
        _online.value = probe()
    }

    private fun probe(): Boolean {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return true
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (nif.isUp && !nif.isLoopback && nif.inetAddresses.hasMoreElements()) {
                    return true
                }
            }
            false
        }.getOrDefault(true)
    }

    fun isOnline(ctx: Context): Boolean = probe()

    fun refresh(ctx: Context) {
        _online.value = probe()
    }
}
