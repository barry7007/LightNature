package com.thelightphone.nature.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/**
 * Artsdatabanken answers are cached so the same species is never looked up twice.
 * Ported from light-botany, where it backs the Norwegian plant names; here it serves
 * both kingdoms, since Artsdatabanken covers all Norwegian species.
 *
 * [scientificName] is stored lowercase and trimmed as the lookup key. A null
 * [vernacularName] is a real cached answer — "Artsdatabanken has no Norwegian name for
 * this" — not a cache miss, which is why absence is stored rather than skipped.
 */
@Entity(tableName = "norwegian_name_cache")
data class NorwegianNameCacheEntity(
    @PrimaryKey val scientificName: String,
    val vernacularName: String?,
    val foundInNorway: Boolean,
)

@Dao
interface NorwegianNameCacheDao {
    @Query("SELECT * FROM norwegian_name_cache WHERE scientificName = :key")
    fun get(key: String): NorwegianNameCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(entity: NorwegianNameCacheEntity)
}
