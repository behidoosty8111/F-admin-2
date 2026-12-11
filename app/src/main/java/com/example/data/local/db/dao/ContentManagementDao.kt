package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.db.entity.ContentImportHistoryEntity
import com.example.data.local.db.entity.ContentPackageEntity
import com.example.data.local.db.entity.ContentVersionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ContentManagementDao {
  @Query("SELECT * FROM content_packages ORDER BY updated_at DESC")
  fun observeContentPackages(): Flow<List<ContentPackageEntity>>

  @Query("SELECT * FROM content_versions ORDER BY recorded_at DESC")
  fun observeContentVersions(): Flow<List<ContentVersionEntity>>

  @Query("SELECT * FROM content_import_history ORDER BY imported_at DESC")
  fun observeImportHistory(): Flow<List<ContentImportHistoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertContentPackage(contentPackage: ContentPackageEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertImportHistory(entry: ContentImportHistoryEntity): Long
}
