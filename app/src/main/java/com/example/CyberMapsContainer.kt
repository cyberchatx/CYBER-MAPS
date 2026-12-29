package com.example

import android.annotation.SuppressLint
import android.content.Context
import androidx.room.Room
import com.example.data.local.CyberMapsDatabase
import com.example.data.local.SettingsStore
import com.example.data.repository.CyberMapsRepository

/**
 * Thread-sicherer lokaler Dependency-Container (ohne zwingende Application-Subklasse),
 * damit die App auch nach inkrementellen Deployments zuverlässig startet.
 */
object CyberMapsContainer {

    @Volatile
    private var databaseInstance: CyberMapsDatabase? = null

    @SuppressLint("StaticFieldLeak") // hält ausschließlich applicationContext
    @Volatile
    private var settingsInstance: SettingsStore? = null

    @Volatile
    private var repositoryInstance: CyberMapsRepository? = null

    val navigationHub: com.example.navigation.NavigationStateHub by lazy {
        com.example.navigation.NavigationStateHub()
    }

    fun getDatabase(context: Context): CyberMapsDatabase {
        return databaseInstance ?: synchronized(this) {
            databaseInstance ?: Room.databaseBuilder(
                context.applicationContext,
                CyberMapsDatabase::class.java,
                "cyber_maps_x_local.db",
            ).build().also { databaseInstance = it }
        }
    }

    fun getSettingsStore(context: Context): SettingsStore {
        return settingsInstance ?: synchronized(this) {
            settingsInstance ?: SettingsStore(context.applicationContext)
                .also { settingsInstance = it }
        }
    }

    fun getRepository(context: Context): CyberMapsRepository {
        return repositoryInstance ?: synchronized(this) {
            repositoryInstance ?: CyberMapsRepository(
                database = getDatabase(context),
                settingsStore = getSettingsStore(context),
            ).also { repositoryInstance = it }
        }
    }
}
