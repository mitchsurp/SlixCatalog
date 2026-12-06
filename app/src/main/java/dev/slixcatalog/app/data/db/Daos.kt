package dev.slixcatalog.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogDao {

    @Query("SELECT * FROM catalog_items ORDER BY seriesPath COLLATE NOCASE ASC, fileName COLLATE NOCASE ASC")
    fun observeAllCatalog(): Flow<List<CatalogItemEntity>>

    @Query("SELECT * FROM catalog_items")
    suspend fun getAllCatalog(): List<CatalogItemEntity>

    @Query("SELECT * FROM catalog_items WHERE uid = :uid LIMIT 1")
    suspend fun getCatalogByUid(uid: String): CatalogItemEntity?

    @Query("SELECT DISTINCT language FROM catalog_items ORDER BY language COLLATE NOCASE ASC")
    fun observeLanguages(): Flow<List<String>>

    @Query("DELETE FROM catalog_items")
    suspend fun clearCatalog()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCatalogItems(items: List<CatalogItemEntity>)

    @Transaction
    suspend fun replaceCatalog(items: List<CatalogItemEntity>) {
        clearCatalog()
        insertCatalogItems(items)
    }
}

@Dao
interface CustomDao {

    @Query("SELECT * FROM custom_items ORDER BY importedAt DESC")
    fun observeAllCustom(): Flow<List<CustomItemEntity>>

    @Query("SELECT * FROM custom_items")
    suspend fun getAllCustom(): List<CustomItemEntity>

    @Query("SELECT * FROM custom_items WHERE uid = :uid LIMIT 1")
    suspend fun getCustomByUid(uid: String): CustomItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustom(item: CustomItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllCustom(items: List<CustomItemEntity>)

    @Query("DELETE FROM custom_items WHERE uid = :uid")
    suspend fun deleteCustom(uid: String)
}

@Dao
interface MetadataDao {

    @Query("SELECT * FROM tonie_metadata")
    fun observeAllMetadata(): Flow<List<TonieMetadataEntity>>

    @Query("SELECT * FROM tonie_metadata")
    suspend fun getAllMetadata(): List<TonieMetadataEntity>

    @Query("DELETE FROM tonie_metadata")
    suspend fun clearMetadata()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMetadata(items: List<TonieMetadataEntity>)

    @Transaction
    suspend fun replaceMetadata(items: List<TonieMetadataEntity>) {
        clearMetadata()
        insertMetadata(items)
    }
}

@Dao
interface MatchOverrideDao {

    @Query("SELECT * FROM match_overrides")
    fun observeAllOverrides(): Flow<List<MatchOverrideEntity>>

    @Query("SELECT * FROM match_overrides")
    suspend fun getAllOverrides(): List<MatchOverrideEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOverride(entity: MatchOverrideEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOverrides(entities: List<MatchOverrideEntity>)

    @Query("DELETE FROM match_overrides WHERE uid = :uid")
    suspend fun deleteOverride(uid: String)
}

@Dao
interface UserActivityDao {

    @Query("SELECT * FROM user_activity")
    fun observeAllActivity(): Flow<List<UserActivityEntity>>

    @Query("SELECT * FROM user_activity")
    suspend fun getAllActivity(): List<UserActivityEntity>

    @Query("SELECT * FROM user_activity WHERE uid = :uid LIMIT 1")
    suspend fun getByUid(uid: String): UserActivityEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertActivity(entity: UserActivityEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertActivities(entities: List<UserActivityEntity>)
}
