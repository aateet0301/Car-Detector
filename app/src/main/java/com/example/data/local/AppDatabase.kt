package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [CarScanEntity::class], version = 3, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun carScanDao(): CarScanDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE car_scans ADD COLUMN vehicleSegment TEXT NOT NULL DEFAULT 'Passenger Automobile'")
                db.execSQL("ALTER TABLE car_scans ADD COLUMN torque TEXT NOT NULL DEFAULT 'Factory Rated'")
                db.execSQL("ALTER TABLE car_scans ADD COLUMN transmission TEXT NOT NULL DEFAULT 'Manual / Automatic'")
                db.execSQL("ALTER TABLE car_scans ADD COLUMN fuelType TEXT NOT NULL DEFAULT 'Petrol'")
                db.execSQL("ALTER TABLE car_scans ADD COLUMN topSpeedMileage TEXT NOT NULL DEFAULT 'Standard Rating'")
                db.execSQL("ALTER TABLE car_scans ADD COLUMN dimensionsWeight TEXT NOT NULL DEFAULT 'Standard Dimensions'")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "autolens_cars_db"
                )
                    .addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigration(true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
