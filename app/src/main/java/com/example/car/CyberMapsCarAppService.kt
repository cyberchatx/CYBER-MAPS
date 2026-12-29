package com.example.car

import android.content.pm.ApplicationInfo
import androidx.car.app.CarAppService
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator

/**
 * Einstiegspunkt für Android Auto (Car App Library, Kategorie NAVIGATION).
 * In Debug-Builds für Desktop Head Unit (DHU) und Entwicklertests freigegeben,
 * in Release-Builds streng über die offizielle Host-Allowlist abgesichert.
 */
class CyberMapsCarAppService : CarAppService() {

    override fun createHostValidator(): HostValidator {
        val isDebuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        return if (isDebuggable) {
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        } else {
            HostValidator.Builder(applicationContext)
                .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
                .build()
        }
    }

    override fun onCreateSession(): Session = CyberMapsCarSession()
}
