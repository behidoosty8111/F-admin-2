package com.example.domain.contentimport

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.CharacterCodingException
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

data class ExtractedZipJsonEntry(
  val entryPath: String,
  val sizeBytes: Long,
  val sha256Hex: String,
  val rawJson: String,
)

data class ExtractedZipAssetEntry(
  val entryPath: String,
  val sizeBytes: Long,
  val sha256Hex: String,
  val bytes: ByteArray,
)

data class ExtractedZipPackageData(
  val archiveSha256Hex: String,
  val archiveSizeBytes: Long,
  val manifestEntry: ExtractedZipJsonEntry,
  val moduleEntriesByPath: Map<String, ExtractedZipJsonEntry>,
  val assetEntriesByPath: Map<String, ExtractedZipAssetEntry>,
)

sealed interface ZipExtractionResult {
  data class Success(val data: ExtractedZipPackageData) : ZipExtractionResult

  data class Failure(
    val errorCode: SafReadErrorCode,
    val messageEn: String,
    val messageFa: String,
  ) : ZipExtractionResult
}

/**
 * Validates and temporarily extracts modular F ADMIN course `.zip` packages into an isolated
 * staging directory inside app cache, guaranteeing cleanup in `finally` regardless of outcome.
 */
class SafeZipPackageExtractor(
  private val stagingParentDir: File,
  private val maxArchiveBytes: Long = ZipPackageContract.MAX_ARCHIVE_BYTES,
  private val maxTotalUncompressedBytes: Long = ZipPackageContract.MAX_TOTAL_UNCOMPRESSED_BYTES,
  private val maxEntryCount: Int = ZipPackageContract.MAX_ENTRY_COUNT,
  private val maxSingleJsonBytes: Long = ZipPackageContract.MAX_SINGLE_JSON_BYTES,
  private val maxCompressionRatio: Long = ZipPackageContract.MAX_COMPRESSION_RATIO,
) {

  fun extractFromStream(input: InputStream): ZipExtractionResult {
    val sessionDir = File(stagingParentDir, "zip_${UUID.randomUUID()}")
    val archiveFile = File(sessionDir, "package.zip")
    val extractedRoot = File(sessionDir, "extracted")
    try {
      if (!sessionDir.mkdirs() && !sessionDir.exists()) {
        return fail(
          SafReadErrorCode.IO_ERROR,
          "Unable to create isolated temporary staging directory for ZIP extraction.",
          "ایجاد پوشه موقت امن برای بررسی فایل ZIP ممکن نشد.",
        )
      }
      if (!extractedRoot.mkdirs() && !extractedRoot.exists()) {
        return fail(
          SafReadErrorCode.IO_ERROR,
          "Unable to create extraction staging workspace.",
          "ایجاد فضای استخراج موقت برای فایل ZIP ممکن نشد.",
        )
      }

      val (archiveSize, archiveSha256) = copyStreamBounded(input, archiveFile)
      if (archiveSize == 0L) {
        return fail(
          SafReadErrorCode.EMPTY_FILE,
          "Selected ZIP archive is empty (0 bytes).",
          "فایل ZIP انتخاب‌شده خالی است (۰ بایت).",
        )
      }

      val cdHeaderMap = scanAndValidateZipHeaders(archiveFile)
      return extractAndVerifyEntries(
        archiveFile = archiveFile,
        archiveSize = archiveSize,
        archiveSha256 = archiveSha256,
        extractedRoot = extractedRoot,
        cdCompressedSizeByName = cdHeaderMap,
      )
    } catch (e: ZipSecurityAbortException) {
      return fail(e.errorCode, e.messageEn, e.messageFa)
    } catch (e: CharacterCodingException) {
      return fail(
        SafReadErrorCode.INVALID_UTF8,
        "A JSON or entry path inside the ZIP archive is not valid UTF-8: ${e.message ?: "encoding error"}.",
        "یکی از فایل‌های JSON یا نام‌های داخل ZIP دارای رمزگذاری معتبر UTF-8 نیست.",
      )
    } catch (e: ZipException) {
      return fail(
        SafReadErrorCode.ZIP_INVALID_ARCHIVE,
        "Malformed or unsupported ZIP archive: ${e.message ?: "ZIP parse error"}.",
        "ساختار فایل ZIP معتبر نیست یا آسیب دیده است.",
      )
    } catch (e: IOException) {
      return fail(
        SafReadErrorCode.IO_ERROR,
        "Failed while reading or extracting ZIP archive: ${e.message ?: "I/O error"}.",
        "خطا در خواندن یا استخراج موقت فایل ZIP رخ داد.",
      )
    } finally {
      sessionDir.deleteRecursively()
    }
  }

  private fun copyStreamBounded(input: InputStream, destFile: File): Pair<Long, String> {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var total = 0L
    FileOutputStream(destFile).use { out ->
      while (true) {
        val read = input.read(buffer)
        if (read <= 0) break
        total += read.toLong()
        if (total > maxArchiveBytes) {
          throw ZipSecurityAbortException(
            SafReadErrorCode.FILE_TOO_LARGE,
            "Selected ZIP archive exceeds the ${maxArchiveBytes / (1024L * 1024L)} MiB limit.",
            "حجم فایل ZIP از سقف مجاز ${maxArchiveBytes / (1024L * 1024L)} مگابایت بیشتر است.",
          )
        }
        digest.update(buffer, 0, read)
        out.write(buffer, 0, read)
      }
    }
    return total to digest.digest().toHex()
  }

  private fun scanAndValidateZipHeaders(archiveFile: File): Map<String, Long> {
    val fileLength = archiveFile.length()
    if (fileLength < 22L) {
      throw ZipSecurityAbortException(
        SafReadErrorCode.ZIP_INVALID_ARCHIVE,
        "Selected file is not a valid ZIP archive.",
        "فایل انتخاب‌شده یک آرشیو ZIP معتبر نیست.",
      )
    }

    val compressedSizes = LinkedHashMap<String, Long>()
    val seenNames = HashSet<String>()
    val seenLowerNames = HashSet<String>()

    RandomAccessFile(archiveFile, "r").use { raf ->
      // Verify local file header magic at offset 0 (PK\x03\x04) or empty archive EOCD (PK\x05\x06).
      val magic = ByteArray(4)
      raf.seek(0)
      raf.readFully(magic)
      val isLocalOrEmpty = (magic[0] == 0x50.toByte() && magic[1] == 0x4B.toByte() &&
        ((magic[2] == 0x03.toByte() && magic[3] == 0x04.toByte()) ||
          (magic[2] == 0x05.toByte() && magic[3] == 0x06.toByte())))
      if (!isLocalOrEmpty) {
        throw ZipSecurityAbortException(
          SafReadErrorCode.ZIP_INVALID_ARCHIVE,
          "Selected file does not have a valid ZIP header signature.",
          "فایل انتخاب‌شده فاقد امضای معتبر فرمت ZIP است.",
        )
      }

      // Locate End of Central Directory (PK\x05\x06) scanning from end up to 65557 bytes.
      val searchWindow = minOf(fileLength, 65_557L).toInt()
      val tailBytes = ByteArray(searchWindow)
      raf.seek(fileLength - searchWindow)
      raf.readFully(tailBytes)

      var eocdOffsetInTail = -1
      for (i in (searchWindow - 22) downTo 0) {
        if (tailBytes[i] == 0x50.toByte() &&
          tailBytes[i + 1] == 0x4B.toByte() &&
          tailBytes[i + 2] == 0x05.toByte() &&
          tailBytes[i + 3] == 0x06.toByte()
        ) {
          val commentLen = u16(tailBytes, i + 20)
          if (i + 22 + commentLen == searchWindow) {
            eocdOffsetInTail = i
            break
          }
        }
      }

      if (eocdOffsetInTail < 0) {
        throw ZipSecurityAbortException(
          SafReadErrorCode.ZIP_INVALID_ARCHIVE,
          "ZIP End-of-Central-Directory record could not be located.",
          "فهرست مرکزی فایل ZIP یافت نشد یا آرشیو ناقص است.",
        )
      }

      val diskNum = u16(tailBytes, eocdOffsetInTail + 4)
      val cdStartDisk = u16(tailBytes, eocdOffsetInTail + 6)
      val entriesOnDisk = u16(tailBytes, eocdOffsetInTail + 8)
      val totalEntries = u16(tailBytes, eocdOffsetInTail + 10)
      val cdSize = u32(tailBytes, eocdOffsetInTail + 12)
      val cdOffset = u32(tailBytes, eocdOffsetInTail + 16)

      if (diskNum != 0 || cdStartDisk != 0 || entriesOnDisk != totalEntries) {
        throw ZipSecurityAbortException(
          SafReadErrorCode.ZIP_SECURITY_VIOLATION,
          "Multi-disk or spanned ZIP archives are not permitted.",
          "آرشیوهای ZIP چندبخشی پشتیبانی نمی‌شوند.",
        )
      }
      if (totalEntries == 0xFFFF || cdSize == 0xFFFFFFFFL || cdOffset == 0xFFFFFFFFL) {
        throw ZipSecurityAbortException(
          SafReadErrorCode.ZIP_SECURITY_VIOLATION,
          "Zip64 archives exceeding standard 32-bit bounds are rejected.",
          "آرشیوهای Zip64 فراتر از سقف استاندارد پشتیبانی نمی‌شوند.",
        )
      }
      if (totalEntries > maxEntryCount) {
        throw ZipSecurityAbortException(
          SafReadErrorCode.ZIP_SECURITY_VIOLATION,
          "ZIP archive contains too many entries (max allowed: $maxEntryCount).",
          "تعداد فایل‌های داخل آرشیو ZIP از سقف مجاز ($maxEntryCount) بیشتر است.",
        )
      }
      if (cdOffset + cdSize > fileLength) {
        throw ZipSecurityAbortException(
          SafReadErrorCode.ZIP_INVALID_ARCHIVE,
          "ZIP Central Directory bounds extend beyond archive file size.",
          "ساختار فهرست مرکزی فایل ZIP نامعتبر است.",
        )
      }

      val cdBytes = ByteArray(cdSize.toInt())
      raf.seek(cdOffset)
      raf.readFully(cdBytes)

      var pos = 0
      var count = 0
      val localHeaderBuf = ByteArray(30)

      while (pos < cdBytes.size) {
        if (pos + 46 > cdBytes.size) {
          throw ZipSecurityAbortException(
            SafReadErrorCode.ZIP_INVALID_ARCHIVE,
            "Truncated Central Directory header in ZIP archive.",
            "ساختار فهرست مرکزی فایل ZIP ناقص است.",
          )
        }
        val sigOk = cdBytes[pos] == 0x50.toByte() &&
          cdBytes[pos + 1] == 0x4B.toByte() &&
          cdBytes[pos + 2] == 0x01.toByte() &&
          cdBytes[pos + 3] == 0x02.toByte()
        if (!sigOk) {
          throw ZipSecurityAbortException(
            SafReadErrorCode.ZIP_INVALID_ARCHIVE,
            "Corrupt Central Directory signature in ZIP archive.",
            "امضای فهرست مرکزی فایل ZIP آسیب دیده است.",
          )
        }

        count++
        if (count > maxEntryCount) {
          throw ZipSecurityAbortException(
            SafReadErrorCode.ZIP_SECURITY_VIOLATION,
            "ZIP archive exceeds maximum entry limit ($maxEntryCount).",
            "تعداد فایل‌های داخل ZIP از سقف مجاز ($maxEntryCount) بیشتر است.",
          )
        }

        val versionMadeBy = u16(cdBytes, pos + 4)
        val gpbf = u16(cdBytes, pos + 8)
        val method = u16(cdBytes, pos + 10)
        val compressedSize = u32(cdBytes, pos + 20)
        val uncompressedSize = u32(cdBytes, pos + 24)
        val fileNameLen = u16(cdBytes, pos + 28)
        val extraLen = u16(cdBytes, pos + 30)
        val commentLen = u16(cdBytes, pos + 32)
        val externalAttr = u32(cdBytes, pos + 38)
        val localHeaderOffset = u32(cdBytes, pos + 42)

        val headerEnd = pos + 46 + fileNameLen + extraLen + commentLen
        if (headerEnd > cdBytes.size) {
          throw ZipSecurityAbortException(
            SafReadErrorCode.ZIP_INVALID_ARCHIVE,
            "Malformed ZIP entry metadata lengths.",
            "اطلاعات یکی از فایل‌های داخل ZIP نامعتبر است.",
          )
        }

        val nameBytes = cdBytes.copyOfRange(pos + 46, pos + 46 + fileNameLen)
        val rawEntryName = AndroidSafJsonFileReader.decodeStrictUtf8(nameBytes)

        // Reject encrypted entries immediately (bit 0 = encrypted, method 99 = WinZip AES).
        if ((gpbf and 0x0001) != 0 || method == 99) {
          throw ZipSecurityAbortException(
            SafReadErrorCode.ZIP_SECURITY_VIOLATION,
            "Encrypted ZIP entry '$rawEntryName' is prohibited.",
            "آرشیو ZIP رمزگذاری‌شده یا دارای فایل رمزدار («$rawEntryName») مجاز نیست.",
          )
        }

        // Reject symlinks (Unix/macOS S_IFLNK = 0xA000 in upper 16 bits, or Windows reparse point 0x400).
        val creatorOs = (versionMadeBy ushr 8) and 0xFF
        val unixMode = ((externalAttr ushr 16) and 0xF000L).toInt()
        if ((creatorOs == 3 || creatorOs == 19) && unixMode == 0xA000) {
          throw ZipSecurityAbortException(
            SafReadErrorCode.ZIP_SECURITY_VIOLATION,
            "Symbolic link entry '$rawEntryName' inside ZIP is prohibited.",
            "وجود پیوند نمادین (Symlink) با نام «$rawEntryName» در فایل ZIP مجاز نیست.",
          )
        }
        if ((creatorOs == 0 || creatorOs == 10 || creatorOs == 11 || creatorOs == 14) &&
          (externalAttr and 0x0400L) != 0L
        ) {
          throw ZipSecurityAbortException(
            SafReadErrorCode.ZIP_SECURITY_VIOLATION,
            "Reparse point / link entry '$rawEntryName' inside ZIP is prohibited.",
            "وجود پیوند سیستمی نامعتبر با نام «$rawEntryName» در فایل ZIP مجاز نیست.",
          )
        }

        // Verify Local File Header flag matches (catches header tampering/encryption mismatch).
        if (localHeaderOffset + 30 <= fileLength) {
          raf.seek(localHeaderOffset)
          raf.readFully(localHeaderBuf)
          val localGpbf = u16(localHeaderBuf, 6)
          if ((localGpbf and 0x0001) != 0) {
            throw ZipSecurityAbortException(
              SafReadErrorCode.ZIP_SECURITY_VIOLATION,
              "Encrypted ZIP entry '$rawEntryName' is prohibited.",
              "فایل رمزدار «$rawEntryName» داخل آرشیو ZIP مجاز نیست.",
            )
          }
        }

        // Validate entry path syntax & extension & duplicates.
        val normalizedName = validateEntryPathSyntax(rawEntryName)
        if (!seenNames.add(normalizedName) || !seenLowerNames.add(normalizedName.lowercase(Locale.US))) {
          throw ZipSecurityAbortException(
            SafReadErrorCode.ZIP_SECURITY_VIOLATION,
            "Duplicate ZIP entry path '$rawEntryName' detected.",
            "مسیر تکراری «$rawEntryName» در آرشیو ZIP شناسایی شد.",
          )
        }

        if (!rawEntryName.endsWith("/")) {
          validateAllowedEntryPathAndExtension(normalizedName)
          if (compressedSize != 0xFFFFFFFFL) {
            if (uncompressedSize > maxTotalUncompressedBytes) {
              throw ZipSecurityAbortException(
                SafReadErrorCode.FILE_TOO_LARGE,
                "ZIP entry '$normalizedName' declares oversized uncompressed payload.",
                "حجم استخراجی فایل «$normalizedName» از سقف مجاز فراتر می‌رود.",
              )
            }
            if (uncompressedSize > ZipPackageContract.RATIO_CHECK_MIN_UNCOMPRESSED_BYTES &&
              compressedSize > 0L &&
              uncompressedSize > compressedSize * maxCompressionRatio
            ) {
              throw ZipSecurityAbortException(
                SafReadErrorCode.ZIP_SECURITY_VIOLATION,
                "ZIP entry '$normalizedName' exceeds maximum compression ratio ($maxCompressionRatio:1).",
                "نسبت فشرده‌سازی فایل «$normalizedName» مشکوک و بیشتر از سقف مجاز ($maxCompressionRatio:1) است.",
              )
            }
          }
          compressedSizes[normalizedName] = compressedSize
        }

        pos = headerEnd
      }
    }

    return compressedSizes
  }

  private fun extractAndVerifyEntries(
    archiveFile: File,
    archiveSize: Long,
    archiveSha256: String,
    extractedRoot: File,
    cdCompressedSizeByName: Map<String, Long>,
  ): ZipExtractionResult {
    val canonicalRoot = extractedRoot.canonicalFile
    val canonicalRootPrefix = canonicalRoot.path + File.separator

    var entryCount = 0
    var totalUncompressedBytes = 0L
    var manifestEntry: ExtractedZipJsonEntry? = null
    val moduleEntries = LinkedHashMap<String, ExtractedZipJsonEntry>()
    val assetEntries = LinkedHashMap<String, ExtractedZipAssetEntry>()
    val seenStreamEntries = HashSet<String>()

    FileInputStream(archiveFile).use { fis ->
      ZipInputStream(fis).use { zis ->
        while (true) {
          val entry: ZipEntry = zis.nextEntry ?: break
          entryCount++
          if (entryCount > maxEntryCount) {
            return fail(
              SafReadErrorCode.ZIP_SECURITY_VIOLATION,
              "ZIP archive exceeds maximum entry count ($maxEntryCount).",
              "تعداد فایل‌های داخل آرشیو ZIP از سقف مجاز ($maxEntryCount) بیشتر است.",
            )
          }

          val rawName = entry.name
          val normalizedName = validateEntryPathSyntax(rawName)
          if (entry.isDirectory) {
            validateAllowedDirectoryPath(normalizedName)
            val dirFile = File(canonicalRoot, normalizedName.trimEnd('/'))
            ensureCanonicalContainment(dirFile, canonicalRootPrefix, allowRootEqual = true)
            dirFile.mkdirs()
            zis.closeEntry()
            continue
          }

          validateAllowedEntryPathAndExtension(normalizedName)
          if (!seenStreamEntries.add(normalizedName.lowercase(Locale.US))) {
            return fail(
              SafReadErrorCode.ZIP_SECURITY_VIOLATION,
              "Duplicate ZIP entry '$normalizedName' encountered during extraction.",
              "فایل تکراری «$normalizedName» هنگام استخراج ZIP شناسایی شد.",
            )
          }

          val targetFile = File(canonicalRoot, normalizedName)
          val canonicalTarget = ensureCanonicalContainment(targetFile, canonicalRootPrefix, allowRootEqual = false)
          canonicalTarget.parentFile?.mkdirs()

          val isJsonEntry = normalizedName.endsWith(".json", ignoreCase = true)
          val perEntryLimit = if (isJsonEntry) maxSingleJsonBytes else maxTotalUncompressedBytes

          val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
          val digest = MessageDigest.getInstance("SHA-256")
          var entryReadBytes = 0L

          // Stream using actual decompressed byte count; never trust ZipEntry.size.
          FileOutputStream(canonicalTarget).use { out ->
            while (true) {
              val read = zis.read(buffer)
              if (read <= 0) break
              entryReadBytes += read.toLong()
              totalUncompressedBytes += read.toLong()

              if (entryReadBytes > perEntryLimit) {
                throw ZipSecurityAbortException(
                  SafReadErrorCode.FILE_TOO_LARGE,
                  if (isJsonEntry) {
                    "JSON file '$normalizedName' exceeds the ${maxSingleJsonBytes / (1024L * 1024L)} MiB limit."
                  } else {
                    "Asset '$normalizedName' exceeds allowed uncompressed size."
                  },
                  if (isJsonEntry) {
                    "حجم فایل JSON «$normalizedName» از سقف مجاز ${maxSingleJsonBytes / (1024L * 1024L)} مگابایت بیشتر است."
                  } else {
                    "حجم فایل «$normalizedName» از سقف مجاز استخراج بیشتر است."
                  },
                )
              }
              if (totalUncompressedBytes > maxTotalUncompressedBytes) {
                throw ZipSecurityAbortException(
                  SafReadErrorCode.FILE_TOO_LARGE,
                  "Total extracted ZIP content exceeds the ${maxTotalUncompressedBytes / (1024L * 1024L)} MiB security limit.",
                  "مجموع حجم استخراج‌شده از فایل ZIP از سقف مجاز ${maxTotalUncompressedBytes / (1024L * 1024L)} مگابایت بیشتر است.",
                )
              }

              digest.update(buffer, 0, read)
              out.write(buffer, 0, read)
            }
          }
          zis.closeEntry()

          // Verify actual decompressed bytes against reported compressed size (Zip Bomb protection).
          val compressedSize = entry.compressedSize.takeIf { it >= 0L }
            ?: cdCompressedSizeByName[normalizedName]
            ?: -1L
          if (compressedSize == 0L && entryReadBytes > 0L) {
            throw ZipSecurityAbortException(
              SafReadErrorCode.ZIP_SECURITY_VIOLATION,
              "Suspicious zero-byte compressed entry '$normalizedName' expanded to $entryReadBytes bytes.",
              "نسبت فشرده‌سازی فایل «$normalizedName» نامعتبر است.",
            )
          }
          if (entryReadBytes > ZipPackageContract.RATIO_CHECK_MIN_UNCOMPRESSED_BYTES &&
            compressedSize > 0L &&
            entryReadBytes > compressedSize * maxCompressionRatio
          ) {
            throw ZipSecurityAbortException(
              SafReadErrorCode.ZIP_SECURITY_VIOLATION,
              "Compression ratio of '$normalizedName' exceeds $maxCompressionRatio:1 (potential Zip Bomb).",
              "نسبت فشرده‌سازی فایل «$normalizedName» از سقف ایمن ($maxCompressionRatio:1) بیشتر است.",
            )
          }
          if (totalUncompressedBytes > ZipPackageContract.RATIO_CHECK_MIN_UNCOMPRESSED_BYTES &&
            archiveSize > 0L &&
            totalUncompressedBytes > archiveSize * maxCompressionRatio
          ) {
            throw ZipSecurityAbortException(
              SafReadErrorCode.ZIP_SECURITY_VIOLATION,
              "Archive expansion ratio exceeds $maxCompressionRatio:1 (potential Zip Bomb).",
              "نسبت کل استخراج آرشیو ZIP از سقف مجاز ($maxCompressionRatio:1) بیشتر است.",
            )
          }

          val entryBytes = canonicalTarget.readBytes()
          val entrySha256 = digest.digest().toHex()

          if (isJsonEntry) {
            val decoded = AndroidSafJsonFileReader.decodeStrictUtf8(entryBytes)
            val jsonEntry = ExtractedZipJsonEntry(
              entryPath = normalizedName,
              sizeBytes = entryReadBytes,
              sha256Hex = entrySha256,
              rawJson = decoded,
            )
            if (normalizedName == ZipPackageContract.MANIFEST_FILE_NAME) {
              manifestEntry = jsonEntry
            } else {
              moduleEntries[normalizedName] = jsonEntry
            }
          } else {
            assetEntries[normalizedName] = ExtractedZipAssetEntry(
              entryPath = normalizedName,
              sizeBytes = entryReadBytes,
              sha256Hex = entrySha256,
              bytes = entryBytes,
            )
          }
        }
      }
    }

    val resolvedManifest = manifestEntry ?: return fail(
      SafReadErrorCode.ZIP_MISSING_ENTRY,
      "Required root file '${ZipPackageContract.MANIFEST_FILE_NAME}' is missing from the ZIP package.",
      "فایل الزامی «${ZipPackageContract.MANIFEST_FILE_NAME}» در ریشه فایل ZIP یافت نشد.",
    )

    return ZipExtractionResult.Success(
      ExtractedZipPackageData(
        archiveSha256Hex = archiveSha256,
        archiveSizeBytes = archiveSize,
        manifestEntry = resolvedManifest,
        moduleEntriesByPath = moduleEntries,
        assetEntriesByPath = assetEntries,
      )
    )
  }

  private fun validateEntryPathSyntax(rawName: String): String {
    if (rawName.isBlank()) {
      throw ZipSecurityAbortException(
        SafReadErrorCode.ZIP_SECURITY_VIOLATION,
        "ZIP archive contains an empty entry path.",
        "فایل ZIP دارای یک مسیر خالی و نامعتبر است.",
      )
    }
    if (rawName.indexOf('\u0000') >= 0 || rawName.any { it.code < 32 }) {
      throw ZipSecurityAbortException(
        SafReadErrorCode.ZIP_SECURITY_VIOLATION,
        "ZIP entry path contains prohibited control characters.",
        "نام مسیر داخل ZIP شامل کاراکترهای کنترلی غیرمجاز است.",
      )
    }
    if (rawName.contains('\\') || rawName.startsWith("/") || (rawName.length >= 2 && rawName[1] == ':')) {
      throw ZipSecurityAbortException(
        SafReadErrorCode.ZIP_SECURITY_VIOLATION,
        "Unsafe absolute or Windows-style path '$rawName' rejected (Zip Slip protection).",
        "مسیر مطلق یا ناامن «$rawName» در فایل ZIP مسدود شد.",
      )
    }
    val segments = rawName.trimEnd('/').split('/')
    if (segments.any { it == ".." || it == "." || it.isEmpty() }) {
      throw ZipSecurityAbortException(
        SafReadErrorCode.ZIP_SECURITY_VIOLATION,
        "Path traversal segment in '$rawName' rejected (Zip Slip protection).",
        "تلاش برای خروج از مسیر مجاز در «$rawName» شناسایی و مسدود شد.",
      )
    }
    return rawName
  }

  private fun validateAllowedEntryPathAndExtension(entryPath: String) {
    val lower = entryPath.lowercase(Locale.US)
    val dotIndex = lower.lastIndexOf('.')
    val ext = if (dotIndex >= 0) lower.substring(dotIndex) else ""
    if (ext !in ZipPackageContract.ALLOWED_ENTRY_EXTENSIONS) {
      throw ZipSecurityAbortException(
        SafReadErrorCode.ZIP_SECURITY_VIOLATION,
        "Unsupported or potentially unsafe file '$entryPath' inside ZIP. Only JSON and approved image assets are allowed.",
        "فایل غیرمجاز «$entryPath» در آرشیو ZIP مجاز نیست. فقط فایل‌های JSON و تصاویر مجاز پشتیبانی می‌شوند.",
      )
    }

    val isManifestRoot = entryPath == ZipPackageContract.MANIFEST_FILE_NAME
    val isModuleJson = entryPath.startsWith(ZipPackageContract.MODULES_DIRECTORY) && ext == ".json"
    val isAssetFile = entryPath.startsWith(ZipPackageContract.ASSETS_DIRECTORY) &&
      ext in ZipPackageContract.ALLOWED_ASSET_EXTENSIONS

    if (!isManifestRoot && !isModuleJson && !isAssetFile) {
      throw ZipSecurityAbortException(
        SafReadErrorCode.ZIP_SECURITY_VIOLATION,
        "Entry '$entryPath' violates official ZIP layout (manifest.json, modules/*.json, or assets/*).",
        "مسیر فایل «$entryPath» با ساختار استاندارد ZIP (manifest.json، modules/*.json یا assets/*) مطابقت ندارد.",
      )
    }
  }

  private fun validateAllowedDirectoryPath(dirEntryPath: String) {
    val withSlash = if (dirEntryPath.endsWith("/")) dirEntryPath else "$dirEntryPath/"
    val allowed = withSlash.startsWith(ZipPackageContract.MODULES_DIRECTORY) ||
      withSlash.startsWith(ZipPackageContract.ASSETS_DIRECTORY)
    if (!allowed) {
      throw ZipSecurityAbortException(
        SafReadErrorCode.ZIP_SECURITY_VIOLATION,
        "Unexpected directory '$dirEntryPath' outside modules/ or assets/ in ZIP package.",
        "پوشه غیرمجاز «$dirEntryPath» خارج از مسیر modules/ یا assets/ در فایل ZIP مجاز نیست.",
      )
    }
  }

  private fun ensureCanonicalContainment(
    target: File,
    canonicalRootPrefix: String,
    allowRootEqual: Boolean,
  ): File {
    val canonicalTarget = target.canonicalFile
    val rootNoTrailing = canonicalRootPrefix.removeSuffix(File.separator)
    val isContained = canonicalTarget.path.startsWith(canonicalRootPrefix) ||
      (allowRootEqual && canonicalTarget.path == rootNoTrailing)
    if (!isContained) {
      throw ZipSecurityAbortException(
        SafReadErrorCode.ZIP_SECURITY_VIOLATION,
        "Resolved path '${canonicalTarget.name}' escaped staging directory (Zip Slip protection).",
        "مسیر استخراج فایل از پوشه امن موقت خارج شد و مسدود گردید.",
      )
    }
    return canonicalTarget
  }

  private fun fail(
    code: SafReadErrorCode,
    messageEn: String,
    messageFa: String,
  ) = ZipExtractionResult.Failure(code, messageEn, messageFa)

  private class ZipSecurityAbortException(
    val errorCode: SafReadErrorCode,
    val messageEn: String,
    val messageFa: String,
  ) : IOException(messageEn)

  private fun u16(bytes: ByteArray, offset: Int): Int =
    ByteBuffer.wrap(bytes, offset, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF

  private fun u32(bytes: ByteArray, offset: Int): Long =
    ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL

  private fun ByteArray.toHex(): String =
    joinToString(separator = "") { b -> "%02x".format(b) }
}
