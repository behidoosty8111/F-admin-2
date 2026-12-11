package com.example.data.repository

import com.example.data.local.db.dao.ContentManagementDao
import com.example.data.local.db.entity.ContentImportHistoryEntity
import com.example.data.local.db.entity.ContentPackageEntity
import com.example.data.local.db.entity.ContentVersionEntity
import kotlinx.coroutines.flow.Flow

data class ContentArchitectureReadiness(
  val supportedSchemaMajorVersion: Int = 1,
  val safMimeTypes: List<String> = listOf("application/json"),
  val requiresChecksumVerification: Boolean = true,
  val preservesUserProgressOnUpdate: Boolean = true,
  val importEnginePhase: Int = 3,
)

class ContentPackageRepository(
  private val contentManagementDao: ContentManagementDao,
) {
  val readiness: ContentArchitectureReadiness = ContentArchitectureReadiness()

  fun observePackages(): Flow<List<ContentPackageEntity>> =
    contentManagementDao.observeContentPackages()

  fun observeVersions(): Flow<List<ContentVersionEntity>> =
    contentManagementDao.observeContentVersions()

  fun observeImportHistory(): Flow<List<ContentImportHistoryEntity>> =
    contentManagementDao.observeImportHistory()
}
