package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [ScannedIp::class, CloudflareSyncRule::class], version = 4, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun scannedIpDao(): ScannedIpDao
    abstract fun syncRuleDao(): CloudflareSyncRuleDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "cf_ip_database"
                )
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }

        private fun recreateScannedIps(db: SupportSQLiteDatabase, speedExpr: String) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `scanned_ips_new` (" +
                    "`ip` TEXT NOT NULL, `colo` TEXT NOT NULL, `latency` INTEGER NOT NULL, " +
                    "`speedMbps` REAL NOT NULL DEFAULT 0.0, `isFavorite` INTEGER NOT NULL, " +
                    "`timestamp` INTEGER NOT NULL, PRIMARY KEY(`ip`))"
            )
            db.execSQL(
                "INSERT OR REPLACE INTO `scanned_ips_new` (ip, colo, latency, speedMbps, isFavorite, timestamp) " +
                    "SELECT ip, colo, latency, $speedExpr, isFavorite, timestamp FROM `scanned_ips`"
            )
            db.execSQL("DROP TABLE `scanned_ips`")
            db.execSQL("ALTER TABLE `scanned_ips_new` RENAME TO `scanned_ips`")
        }

        // v2 -> v3: scanned_ips 增加 speedMbps 列，保留已有 IP 和同步规则
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) = recreateScannedIps(db, "0.0")
        }

        // v3 -> v4: 重建表确保结构与实体完全一致（修复旧迁移校验闪退）
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) = recreateScannedIps(db, "speedMbps")
        }
    }
}
