package dev.slixcatalog.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CatalogItemEntity::class,
        CustomItemEntity::class,
        TonieMetadataEntity::class,
        MatchOverrideEntity::class,
        UserActivityEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class SlixCatalogDatabase : RoomDatabase() {

    abstract fun catalogDao(): CatalogDao
    abstract fun customDao(): CustomDao
    abstract fun metadataDao(): MetadataDao
    abstract fun matchOverrideDao(): MatchOverrideDao
    abstract fun userActivityDao(): UserActivityDao

    companion object {
        @Volatile
        private var INSTANCE: SlixCatalogDatabase? = null

        fun getInstance(context: Context): SlixCatalogDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SlixCatalogDatabase::class.java,
                    "slix_catalog.db",
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}
