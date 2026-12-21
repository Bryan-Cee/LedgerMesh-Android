package com.example.arthone.data.db

import androidx.room.Database
import androidx.room.migration.Migration
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.arthone.data.db.dao.AggregateDao
import com.example.arthone.data.db.dao.CategoryDao
import com.example.arthone.data.db.dao.ImportSessionDao
import com.example.arthone.data.db.dao.ObservationDao
import com.example.arthone.data.db.dao.OpsLogDao
import com.example.arthone.data.db.entity.AggregateEntity
import com.example.arthone.data.db.entity.AggregateObservationEntity
import com.example.arthone.data.db.entity.CategoryEntity
import com.example.arthone.data.db.entity.ImportSessionEntity
import com.example.arthone.data.db.entity.ObservationEntity
import com.example.arthone.data.db.entity.OpsLogEntity

@Database(
    entities = [
        ObservationEntity::class,
        AggregateEntity::class,
        AggregateObservationEntity::class,
        ImportSessionEntity::class,
        OpsLogEntity::class,
        CategoryEntity::class
    ],
    version = 4,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class ArthOneDatabase : RoomDatabase() {
    abstract fun observationDao(): ObservationDao
    abstract fun aggregateDao(): AggregateDao
    abstract fun importSessionDao(): ImportSessionDao
    abstract fun opsLogDao(): OpsLogDao
    abstract fun categoryDao(): CategoryDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE aggregates ADD COLUMN isDuplicate INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE aggregates ADD COLUMN reviewStatus TEXT NOT NULL DEFAULT 'PENDING'"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE categories ADD COLUMN parentCategoryId TEXT")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_categories_parentCategoryId " +
                        "ON categories(parentCategoryId)"
                )
            }
        }
    }
}
