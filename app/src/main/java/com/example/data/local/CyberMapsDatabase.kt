package com.example.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "vehicle_profiles")
data class VehicleProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String, // "AUTO" | "TRUCK"
    val heightMeters: Double?,
    val widthMeters: Double?,
    val lengthMeters: Double?,
    val weightTons: Double?,
    val axleLoadTons: Double?,
    val axleCount: Int?,
    val hazmat: Boolean,
    val topSpeedKmh: Int,
    val useTruckRoute: Double,
    val isActive: Boolean,
    val updatedAtMillis: Long,
)

@Entity(tableName = "favorite_places")
data class FavoritePlaceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val address: String,
    val lat: Double,
    val lon: Double,
    val createdAtMillis: Long,
)

@Entity(tableName = "cached_routes")
data class CachedRouteEntity(
    @PrimaryKey val slot: String = "active",
    val routeJson: String,
    val originName: String,
    val destinationName: String,
    val distanceKm: Double,
    val durationSeconds: Double,
    val profileName: String,
    val profileType: String,
    val savedAtMillis: Long,
)

@Dao
interface VehicleProfileDao {
    @Query("SELECT * FROM vehicle_profiles ORDER BY isActive DESC, updatedAtMillis DESC")
    fun observeAll(): Flow<List<VehicleProfileEntity>>

    @Query("SELECT * FROM vehicle_profiles")
    suspend fun getAllOnce(): List<VehicleProfileEntity>

    @Query("SELECT * FROM vehicle_profiles WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): VehicleProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: VehicleProfileEntity)

    @Query("UPDATE vehicle_profiles SET isActive = CASE WHEN id = :activeId THEN 1 ELSE 0 END")
    suspend fun setActive(activeId: String)

    @Delete
    suspend fun delete(profile: VehicleProfileEntity)
}

@Dao
interface FavoritePlaceDao {
    @Query("SELECT * FROM favorite_places ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<FavoritePlaceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(place: FavoritePlaceEntity)

    @Query("DELETE FROM favorite_places WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface CachedRouteDao {
    @Query("SELECT * FROM cached_routes WHERE slot = 'active' LIMIT 1")
    fun observeActiveRoute(): Flow<CachedRouteEntity?>

    @Query("SELECT * FROM cached_routes WHERE slot = 'active' LIMIT 1")
    suspend fun getActiveRouteOnce(): CachedRouteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveActiveRoute(route: CachedRouteEntity)

    @Query("DELETE FROM cached_routes WHERE slot = 'active'")
    suspend fun clearActiveRoute()
}

@Database(
    entities = [
        VehicleProfileEntity::class,
        FavoritePlaceEntity::class,
        CachedRouteEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class CyberMapsDatabase : RoomDatabase() {
    abstract fun vehicleProfileDao(): VehicleProfileDao
    abstract fun favoritePlaceDao(): FavoritePlaceDao
    abstract fun cachedRouteDao(): CachedRouteDao
}
