package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.db.entity.ContentImportHistoryEntity
import com.example.data.local.db.entity.ContentPackageEntity
import com.example.data.local.db.entity.ContentRevisionEntity
import com.example.data.local.db.entity.ContentVersionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ContentManagementDao {
  @Query("SELECT * FROM content_packages ORDER BY updated_at DESC")
  fun observeContentPackages(): Flow<List<ContentPackageEntity>>

  @Query("SELECT * FROM content_versions ORDER BY recorded_at DESC")
  fun observeContentVersions(): Flow<List<ContentVersionEntity>>

  @Query("SELECT * FROM content_revisions ORDER BY recorded_at DESC, revision_id DESC")
  fun observeContentRevisions(): Flow<List<ContentRevisionEntity>>

  @Query("SELECT * FROM content_revisions WHERE package_id = :packageId ORDER BY version_code DESC, revision_id DESC")
  fun observeRevisionsForPackage(packageId: String): Flow<List<ContentRevisionEntity>>

  @Query("SELECT * FROM content_import_history ORDER BY imported_at DESC")
  fun observeImportHistory(): Flow<List<ContentImportHistoryEntity>>

  @Query("SELECT * FROM content_packages WHERE package_id = :packageId LIMIT 1")
  suspend fun getContentPackageByIdOnce(packageId: String): ContentPackageEntity?

  @Query("SELECT * FROM content_packages WHERE package_key = :packageKey LIMIT 1")
  suspend fun getContentPackageByKeyOnce(packageKey: String): ContentPackageEntity?

  @Query("SELECT * FROM content_packages ORDER BY updated_at DESC")
  suspend fun getAllContentPackagesOnce(): List<ContentPackageEntity>

  @Query("SELECT * FROM content_versions WHERE package_id = :packageId AND version_code = :versionCode LIMIT 1")
  suspend fun getVersionForPackageAndCodeOnce(packageId: String, versionCode: Int): ContentVersionEntity?

  @Query("SELECT * FROM content_versions WHERE package_id = :packageId ORDER BY version_code DESC, recorded_at DESC")
  suspend fun getVersionsForPackageOnce(packageId: String): List<ContentVersionEntity>

  @Query("SELECT * FROM content_revisions ORDER BY recorded_at DESC, revision_id DESC")
  suspend fun getAllRevisionsOnce(): List<ContentRevisionEntity>

  @Query("SELECT * FROM content_import_history ORDER BY imported_at DESC")
  suspend fun getAllImportHistoryOnce(): List<ContentImportHistoryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertContentPackage(contentPackage: ContentPackageEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertContentPackageStrict(contentPackage: ContentPackageEntity)

  @Update
  suspend fun updateContentPackage(contentPackage: ContentPackageEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertContentVersion(version: ContentVersionEntity): Long

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertContentRevisions(revisions: List<ContentRevisionEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertImportHistory(entry: ContentImportHistoryEntity): Long
}
