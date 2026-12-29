package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class Converters {
    @TypeConverter fun fromPrayerName(value: PrayerName): String = value.name
    @TypeConverter fun toPrayerName(value: String): PrayerName = PrayerName.valueOf(value)

    @TypeConverter fun fromRouterIntegrationType(value: RouterIntegrationType): String = value.name
    @TypeConverter fun toRouterIntegrationType(value: String): RouterIntegrationType = RouterIntegrationType.valueOf(value)

    @TypeConverter fun fromRouterConnectionStatus(value: RouterConnectionStatus): String = value.name
    @TypeConverter fun toRouterConnectionStatus(value: String): RouterConnectionStatus = RouterConnectionStatus.valueOf(value)

    @TypeConverter fun fromAppLanguage(value: AppLanguage): String = value.name
    @TypeConverter fun toAppLanguage(value: String): AppLanguage = AppLanguage.valueOf(value)

    @TypeConverter fun fromThemePreference(value: ThemePreference): String = value.name
    @TypeConverter fun toThemePreference(value: String): ThemePreference = ThemePreference.valueOf(value)

    @TypeConverter fun fromExecutionMode(value: ExecutionMode): String = value.name
    @TypeConverter fun toExecutionMode(value: String): ExecutionMode = ExecutionMode.valueOf(value)

    @TypeConverter fun fromCalcMethod(value: CalculationMethodOption): String = value.name
    @TypeConverter fun toCalcMethod(value: String): CalculationMethodOption = CalculationMethodOption.valueOf(value)

    @TypeConverter fun fromAsrMethod(value: AsrMethodOption): String = value.name
    @TypeConverter fun toAsrMethod(value: String): AsrMethodOption = AsrMethodOption.valueOf(value)
}

@Database(
    entities = [
        RouterEntity::class,
        PrayerScheduleEntity::class,
        DailyPrayerTimesEntity::class,
        AutomationLogEntity::class,
        AppSettingsEntity::class
    ],
    version = 3,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class WiFiKillerDatabase : RoomDatabase() {
    abstract fun routerDao(): RouterDao
    abstract fun prayerScheduleDao(): PrayerScheduleDao
    abstract fun dailyPrayerTimesDao(): DailyPrayerTimesDao
    abstract fun automationLogDao(): AutomationLogDao
    abstract fun appSettingsDao(): AppSettingsDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE prayer_schedules ADD COLUMN overrideHour INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE prayer_schedules ADD COLUMN overrideMinute INTEGER DEFAULT NULL")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE routers ADD COLUMN remoteManagementEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE routers ADD COLUMN remoteHost TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE routers ADD COLUMN remotePort INTEGER NOT NULL DEFAULT 8888")
                db.execSQL("ALTER TABLE routers ADD COLUMN remoteUseHttps INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun build(context: Context): WiFiKillerDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                WiFiKillerDatabase::class.java,
                "wifi_killer.db"
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
        }

        fun buildInMemory(context: Context): WiFiKillerDatabase {
            return Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                WiFiKillerDatabase::class.java
            ).allowMainThreadQueries().build()
        }
    }
}
