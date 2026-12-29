package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RouterDao {
    @Query("SELECT * FROM routers ORDER BY id DESC LIMIT 1")
    fun observePrimaryRouter(): Flow<RouterEntity?>

    @Query("SELECT * FROM routers ORDER BY id DESC LIMIT 1")
    suspend fun getPrimaryRouter(): RouterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRouter(router: RouterEntity): Long

    @Query("UPDATE routers SET connectionStatus = :status, lastCheckedAt = :checkedAt WHERE id = :id")
    suspend fun updateConnectionStatus(id: Int, status: RouterConnectionStatus, checkedAt: Long)

    @Query("DELETE FROM routers")
    suspend fun deleteAll()
}

@Dao
interface PrayerScheduleDao {
    @Query("SELECT * FROM prayer_schedules ORDER BY id ASC")
    fun observeSchedules(): Flow<List<PrayerScheduleEntity>>

    @Query("SELECT * FROM prayer_schedules ORDER BY id ASC")
    suspend fun getAllSchedules(): List<PrayerScheduleEntity>

    @Query("SELECT * FROM prayer_schedules WHERE id = :id")
    suspend fun getScheduleById(id: Int): PrayerScheduleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(schedules: List<PrayerScheduleEntity>)

    @Update
    suspend fun updateSchedule(schedule: PrayerScheduleEntity)
}

@Dao
interface DailyPrayerTimesDao {
    @Query("SELECT * FROM daily_prayer_times WHERE date >= :fromDate ORDER BY date ASC LIMIT 7")
    fun observeUpcomingWeek(fromDate: String): Flow<List<DailyPrayerTimesEntity>>

    @Query("SELECT * FROM daily_prayer_times WHERE date = :date LIMIT 1")
    fun observeByDate(date: String): Flow<DailyPrayerTimesEntity?>

    @Query("SELECT * FROM daily_prayer_times WHERE date = :date LIMIT 1")
    suspend fun getByDate(date: String): DailyPrayerTimesEntity?

    @Query("SELECT * FROM daily_prayer_times WHERE date >= :fromDate ORDER BY date ASC LIMIT 7")
    suspend fun getUpcomingWeek(fromDate: String): List<DailyPrayerTimesEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(days: List<DailyPrayerTimesEntity>)

    @Query("DELETE FROM daily_prayer_times WHERE date < :olderThanDate")
    suspend fun deleteOlderThan(olderThanDate: String)
}

@Dao
interface AutomationLogDao {
    @Query("SELECT * FROM automation_logs ORDER BY timestamp DESC LIMIT 200")
    fun observeLogs(): Flow<List<AutomationLogEntity>>

    @Query("SELECT * FROM automation_logs WHERE eventKey = :eventKey AND executionStatus = 'SUCCESS' LIMIT 1")
    suspend fun findSuccessfulEvent(eventKey: String): AutomationLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: AutomationLogEntity)

    @Query("DELETE FROM automation_logs")
    suspend fun clearLogs()
}

@Dao
interface AppSettingsDao {
    @Query("SELECT * FROM app_settings WHERE id = 1")
    fun observeSettings(): Flow<AppSettingsEntity?>

    @Query("SELECT * FROM app_settings WHERE id = 1")
    suspend fun getSettings(): AppSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: AppSettingsEntity)
}
