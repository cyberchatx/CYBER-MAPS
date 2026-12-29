package com.example.car

import android.annotation.SuppressLint
import android.content.pm.ApplicationInfo
import androidx.car.app.CarAppService
import androidx.car.app.Session
import androidx.car.app.SessionInfo
import androidx.car.app.validation.HostValidator

/**
 * Einstiegspunkt für Android Auto (Car App Library, Kategorie NAVIGATION).
 * In Debug-Builds für Desktop Head Unit (DHU) und Entwicklertests freigegeben,
 * in Release-Builds streng über die offizielle Host-Allowlist abgesichert.
 */
class CyberMapsCarAppService : CarAppService() {

    // hosts_allowlist_sample ist in androidx.car.app:1.7.0 als privat markiert,
    // enthält aber die offiziellen Google-Auto-Signatur-Hashes für Release-Builds.
    @SuppressLint("PrivateResource")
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

    override fun onCreateSession(sessionInfo: SessionInfo): Session = CyberMapsCarSession()
}
