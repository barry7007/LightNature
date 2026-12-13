package com.thelightphone.nature.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.thelightphone.sdk.SealedLightContext
import com.thelightphone.sdk.buildDatabase

class KindConverter {
    @TypeConverter fun toKind(value: String): Kind = Kind.valueOf(value)
    @TypeConverter fun fromKind(kind: Kind): String = kind.name
}

@Database(
    entities = [Observation::class, NorwegianNameCacheEntity::class],
    version = 2,
    exportSchema = false,
)
@TypeConverters(KindConverter::class)
abstract class NatureDatabase : RoomDatabase() {
    abstract fun observations(): ObservationDao
    abstract fun norwegianNames(): NorwegianNameCacheDao

    companion object {
        const val DATABASE_NAME = "nature.db"

        /**
         * Adds the place name.
         *
         * A migration rather than a rebuild from the backup, which is what earlier
         * schema changes did: by now the table holds finds made in the tool itself,
         * and those exist nowhere else.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE observations ADD COLUMN placeName TEXT")
            }
        }
    }
}

/**
 * Built through the SDK rather than Room's own databaseBuilder: a tool may not import
 * android.content.Context at all (the build fails the policy scan if it does), so
 * [SealedLightContext] is the only handle on the app, and `buildDatabase` is the seam
 * the SDK provides for exactly this. Same shape as light-botany's botanyRepository().
 */
fun SealedLightContext.natureDatabase(): NatureDatabase =
    buildDatabase(
        NatureDatabase::class.java,
        NatureDatabase.DATABASE_NAME,
    ) { addMigrations(NatureDatabase.MIGRATION_1_2) }
