package com.example.domain.contentimport

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale

enum class SafReadErrorCode {
  REMOTE_OR_UNSUPPORTED_URI,
  UNSUPPORTED_FILE_TYPE,
  FILE_NOT_FOUND,
  PERMISSION_DENIED,
  EMPTY_FILE,
  FILE_TOO_LARGE,
  INVALID_UTF8,
  IO_ERROR,
  ZIP_INVALID_ARCHIVE,
  ZIP_SECURITY_VIOLATION,
  ZIP_MISSING_ENTRY,
}

sealed interface SafReadResult {
  data class Success(val metadata: SafSelectedFileMetadata) : SafReadResult

  data class Failure(
    val errorCode: SafReadErrorCode,
    val uriString: String,
    val displayName: String,
    val mimeType: String?,
    val sizeBytes: Long?,
    val messageEn: String,
    val messageFa: String,
  ) : SafReadResult
}

sealed interface SafPackageReadResult {
  data class SingleJson(val metadata: SafSelectedFileMetadata) : SafPackageReadResult

  data class ModularZip(
    val extractedPackage: ExtractedZipPackageData,
    val metadata: SafSelectedFileMetadata,
  ) : SafPackageReadResult

  data class Failure(val failure: SafReadResult.Failure) : SafPackageReadResult
}

interface SafJsonFileReader {
  suspend fun readJsonFile(
    uri: Uri,
    maxBytes: Long = ContentPackageContract.MAX_PACKAGE_BYTES,
  ): SafReadResult
}

interface SafPackageReader : SafJsonFileReader {
  suspend fun readPackageFile(uri: Uri): SafPackageReadResult
}

class AndroidSafJsonFileReader(
  context: Context,
) : SafPackageReader {

  private val appContext = context.applicationContext

  override suspend fun readJsonFile(
    uri: Uri,
    maxBytes: Long,
  ): SafReadResult = withContext(Dispatchers.IO) {
    val uriString = uri.toString()
    val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
    if (scheme != "content" && scheme != "file") {
      return@withContext SafReadResult.Failure(
        errorCode = SafReadErrorCode.REMOTE_OR_UNSUPPORTED_URI,
        uriString = uriString,
        displayName = uri.lastPathSegment ?: "unknown",
        mimeType = null,
        sizeBytes = null,
        messageEn = "Only local offline device files selected via SAF are allowed (unsupported URI scheme '$scheme').",
        messageFa = "تنها فایل‌های آفلاین محلی انتخاب‌شده از طریق مرورگر فایل سیستم پشتیبانی می‌شوند.",
      )
    }

    val resolver = appContext.contentResolver
    val queriedMeta = queryOpenableMetadata(uri)
    val displayName = queriedMeta.displayName
      ?.takeIf { it.isNotBlank() }
      ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
      ?: "package.json"
    val mimeType = runCatching { resolver.getType(uri) }.getOrNull()?.lowercase(Locale.US)
    val reportedSize = queriedMeta.sizeBytes

    if (!isSupportedJsonType(displayName = displayName, mimeType = mimeType)) {
      return@withContext SafReadResult.Failure(
        errorCode = SafReadErrorCode.UNSUPPORTED_FILE_TYPE,
        uriString = uriString,
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = reportedSize,
        messageEn = "Unsupported file type for '$displayName' (${mimeType ?: "unknown MIME"}). Select a .json package file.",
        messageFa = "فرمت فایل «$displayName» پشتیبانی نمی‌شود. لطفاً یک فایل بسته آموزشی با پسوند .json انتخاب کنید.",
      )
    }

    if (reportedSize != null && reportedSize == 0L) {
      return@withContext SafReadResult.Failure(
        errorCode = SafReadErrorCode.EMPTY_FILE,
        uriString = uriString,
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = 0L,
        messageEn = "Selected file '$displayName' is empty (0 bytes).",
        messageFa = "فایل انتخاب‌شده «$displayName» خالی است (۰ بایت).",
      )
    }

    if (reportedSize != null && reportedSize > maxBytes) {
      return@withContext SafReadResult.Failure(
        errorCode = SafReadErrorCode.FILE_TOO_LARGE,
        uriString = uriString,
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = reportedSize,
        messageEn = "Selected file '$displayName' exceeds the ${maxBytes / (1024 * 1024)} MiB offline safety limit.",
        messageFa = "حجم فایل «$displayName» از سقف مجاز ${maxBytes / (1024 * 1024)} مگابایت بیشتر است.",
      )
    }

    val rawBytes: ByteArray = try {
      resolver.openInputStream(uri)?.use { input ->
        readBoundedBytes(input = input, maxBytes = maxBytes)
      } ?: return@withContext SafReadResult.Failure(
        errorCode = SafReadErrorCode.FILE_NOT_FOUND,
        uriString = uriString,
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = reportedSize,
        messageEn = "Unable to open '$displayName'. The file stream is unavailable or no longer exists.",
        messageFa = "باز کردن فایل «$displayName» ممکن نیست. فایل در دسترس نیست یا حذف شده است.",
      )
    } catch (_: SecurityException) {
      return@withContext SafReadResult.Failure(
        errorCode = SafReadErrorCode.PERMISSION_DENIED,
        uriString = uriString,
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = reportedSize,
        messageEn = "Access permission to '$displayName' was revoked or denied by the system.",
        messageFa = "مجوز دسترسی به فایل «$displayName» توسط سیستم لغو یا رد شده است.",
      )
    } catch (_: FileNotFoundException) {
      return@withContext SafReadResult.Failure(
        errorCode = SafReadErrorCode.FILE_NOT_FOUND,
        uriString = uriString,
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = reportedSize,
        messageEn = "File '$displayName' could not be found.",
        messageFa = "فایل «$displayName» یافت نشد.",
      )
    } catch (_: FileSizeLimitExceededException) {
      return@withContext SafReadResult.Failure(
        errorCode = SafReadErrorCode.FILE_TOO_LARGE,
        uriString = uriString,
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = reportedSize,
        messageEn = "Selected file '$displayName' exceeds the ${maxBytes / (1024 * 1024)} MiB offline safety limit.",
        messageFa = "حجم فایل «$displayName» از سقف مجاز ${maxBytes / (1024 * 1024)} مگابایت بیشتر است.",
      )
    } catch (e: IOException) {
      return@withContext SafReadResult.Failure(
        errorCode = SafReadErrorCode.IO_ERROR,
        uriString = uriString,
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = reportedSize,
        messageEn = "Failed to read '$displayName': ${e.message ?: "I/O error"}.",
        messageFa = "خواندن فایل «$displayName» با خطای ورودی/خروجی متوقف شد.",
      )
    }

    if (rawBytes.isEmpty()) {
      return@withContext SafReadResult.Failure(
        errorCode = SafReadErrorCode.EMPTY_FILE,
        uriString = uriString,
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = 0L,
        messageEn = "Selected file '$displayName' is empty (0 bytes).",
        messageFa = "فایل انتخاب‌شده «$displayName» خالی است (۰ بایت).",
      )
    }

    val decodedText = try {
      decodeStrictUtf8(rawBytes)
    } catch (_: CharacterCodingException) {
      return@withContext SafReadResult.Failure(
        errorCode = SafReadErrorCode.INVALID_UTF8,
        uriString = uriString,
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = rawBytes.size.toLong(),
        messageEn = "File '$displayName' is not valid UTF-8 encoded text.",
        messageFa = "فایل «$displayName» دارای رمزگذاری معتبر UTF-8 نیست.",
      )
    }

    if (decodedText.isBlank()) {
      return@withContext SafReadResult.Failure(
        errorCode = SafReadErrorCode.EMPTY_FILE,
        uriString = uriString,
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = rawBytes.size.toLong(),
        messageEn = "Selected file '$displayName' contains only whitespace.",
        messageFa = "فایل انتخاب‌شده «$displayName» بدون محتوای JSON است.",
      )
    }

    val checksum = sha256Hex(rawBytes)
    SafReadResult.Success(
      metadata = SafSelectedFileMetadata(
        uriString = uriString,
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = rawBytes.size.toLong(),
        sha256Checksum = checksum,
        rawJson = decodedText,
        sourceFormat = ContentPackageContract.FORMAT_SINGLE_JSON,
      )
    )
  }

  override suspend fun readPackageFile(uri: Uri): SafPackageReadResult = withContext(Dispatchers.IO) {
    val uriString = uri.toString()
    val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
    if (scheme != "content" && scheme != "file") {
      return@withContext SafPackageReadResult.Failure(
        SafReadResult.Failure(
          errorCode = SafReadErrorCode.REMOTE_OR_UNSUPPORTED_URI,
          uriString = uriString,
          displayName = uri.lastPathSegment ?: "unknown",
          mimeType = null,
          sizeBytes = null,
          messageEn = "Only local offline device files selected via SAF are allowed (unsupported URI scheme '$scheme').",
          messageFa = "تنها فایل‌های آفلاین محلی انتخاب‌شده از طریق مرورگر فایل سیستم پشتیبانی می‌شوند.",
        )
      )
    }

    val resolver = appContext.contentResolver
    val queriedMeta = queryOpenableMetadata(uri)
    val displayName = queriedMeta.displayName
      ?.takeIf { it.isNotBlank() }
      ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
      ?: "package"
    val mimeType = runCatching { resolver.getType(uri) }.getOrNull()?.lowercase(Locale.US)
    val reportedSize = queriedMeta.sizeBytes

    return@withContext when {
      isSupportedZipType(displayName = displayName, mimeType = mimeType) -> {
        readZipPackage(
          uri = uri,
          uriString = uriString,
          displayName = displayName,
          mimeType = mimeType,
          reportedSize = reportedSize,
        )
      }
      isSupportedJsonType(displayName = displayName, mimeType = mimeType) -> {
        when (val jsonRes = readJsonFile(uri)) {
          is SafReadResult.Success -> SafPackageReadResult.SingleJson(jsonRes.metadata)
          is SafReadResult.Failure -> SafPackageReadResult.Failure(jsonRes)
        }
      }
      else -> {
        SafPackageReadResult.Failure(
          SafReadResult.Failure(
            errorCode = SafReadErrorCode.UNSUPPORTED_FILE_TYPE,
            uriString = uriString,
            displayName = displayName,
            mimeType = mimeType,
            sizeBytes = reportedSize,
            messageEn = "Unsupported file type for '$displayName' (${mimeType ?: "unknown MIME"}). Select a .zip or .json course package.",
            messageFa = "فرمت فایل «$displayName» پشتیبانی نمی‌شود. لطفاً یک فایل دوره با پسوند .zip یا .json انتخاب کنید.",
          )
        )
      }
    }
  }

  private fun readZipPackage(
    uri: Uri,
    uriString: String,
    displayName: String,
    mimeType: String?,
    reportedSize: Long?,
  ): SafPackageReadResult {
    val maxArchiveBytes = ZipPackageContract.MAX_ARCHIVE_BYTES
    if (reportedSize != null && reportedSize == 0L) {
      return SafPackageReadResult.Failure(
        SafReadResult.Failure(
          errorCode = SafReadErrorCode.EMPTY_FILE,
          uriString = uriString,
          displayName = displayName,
          mimeType = mimeType,
          sizeBytes = 0L,
          messageEn = "Selected ZIP archive '$displayName' is empty (0 bytes).",
          messageFa = "فایل ZIP انتخاب‌شده «$displayName» خالی است (۰ بایت).",
        )
      )
    }
    if (reportedSize != null && reportedSize > maxArchiveBytes) {
      return SafPackageReadResult.Failure(
        SafReadResult.Failure(
          errorCode = SafReadErrorCode.FILE_TOO_LARGE,
          uriString = uriString,
          displayName = displayName,
          mimeType = mimeType,
          sizeBytes = reportedSize,
          messageEn = "Selected ZIP archive '$displayName' exceeds the ${maxArchiveBytes / (1024 * 1024)} MiB offline safety limit.",
          messageFa = "حجم فایل ZIP «$displayName» از سقف مجاز ${maxArchiveBytes / (1024 * 1024)} مگابایت بیشتر است.",
        )
      )
    }

    val stagingParent = File(appContext.cacheDir, "fadmin_zip_staging")
    val extractor = SafeZipPackageExtractor(stagingParentDir = stagingParent)
    return try {
      val extraction = appContext.contentResolver.openInputStream(uri)?.use { input ->
        extractor.extractFromStream(input)
      } ?: return SafPackageReadResult.Failure(
        SafReadResult.Failure(
          errorCode = SafReadErrorCode.FILE_NOT_FOUND,
          uriString = uriString,
          displayName = displayName,
          mimeType = mimeType,
          sizeBytes = reportedSize,
          messageEn = "Unable to open '$displayName'. The file stream is unavailable or no longer exists.",
          messageFa = "باز کردن فایل «$displayName» ممکن نیست. فایل در دسترس نیست یا حذف شده است.",
        )
      )

      when (extraction) {
        is ZipExtractionResult.Failure -> SafPackageReadResult.Failure(
          SafReadResult.Failure(
            errorCode = extraction.errorCode,
            uriString = uriString,
            displayName = displayName,
            mimeType = mimeType,
            sizeBytes = reportedSize,
            messageEn = extraction.messageEn,
            messageFa = extraction.messageFa,
          )
        )
        is ZipExtractionResult.Success -> {
          val data = extraction.data
          SafPackageReadResult.ModularZip(
            extractedPackage = data,
            metadata = SafSelectedFileMetadata(
              uriString = uriString,
              displayName = displayName,
              mimeType = mimeType ?: "application/zip",
              sizeBytes = data.archiveSizeBytes,
              sha256Checksum = data.archiveSha256Hex,
              rawJson = data.manifestEntry.rawJson,
              sourceFormat = ContentPackageContract.FORMAT_MODULAR_ZIP,
            ),
          )
        }
      }
    } catch (_: SecurityException) {
      SafPackageReadResult.Failure(
        SafReadResult.Failure(
          errorCode = SafReadErrorCode.PERMISSION_DENIED,
          uriString = uriString,
          displayName = displayName,
          mimeType = mimeType,
          sizeBytes = reportedSize,
          messageEn = "Access permission to '$displayName' was revoked or denied by the system.",
          messageFa = "مجوز دسترسی به فایل «$displayName» توسط سیستم لغو یا رد شده است.",
        )
      )
    } catch (_: FileNotFoundException) {
      SafPackageReadResult.Failure(
        SafReadResult.Failure(
          errorCode = SafReadErrorCode.FILE_NOT_FOUND,
          uriString = uriString,
          displayName = displayName,
          mimeType = mimeType,
          sizeBytes = reportedSize,
          messageEn = "File '$displayName' could not be found.",
          messageFa = "فایل «$displayName» یافت نشد.",
        )
      )
    } catch (e: IOException) {
      SafPackageReadResult.Failure(
        SafReadResult.Failure(
          errorCode = SafReadErrorCode.IO_ERROR,
          uriString = uriString,
          displayName = displayName,
          mimeType = mimeType,
          sizeBytes = reportedSize,
          messageEn = "Failed to read ZIP package '$displayName': ${e.message ?: "I/O error"}.",
          messageFa = "خواندن فایل ZIP «$displayName» با خطای ورودی/خروجی متوقف شد.",
        )
      )
    }
  }

  private data class OpenableQueryMeta(
    val displayName: String? = null,
    val sizeBytes: Long? = null,
  )

  private fun queryOpenableMetadata(uri: Uri): OpenableQueryMeta {
    return runCatching {
      appContext.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
        null,
        null,
        null,
      )?.use { cursor ->
        if (!cursor.moveToFirst()) return@use OpenableQueryMeta()
        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
        val name = if (nameIdx >= 0 && !cursor.isNull(nameIdx)) cursor.getString(nameIdx) else null
        val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else null
        OpenableQueryMeta(displayName = name, sizeBytes = size)
      } ?: OpenableQueryMeta()
    }.getOrDefault(OpenableQueryMeta())
  }

  private class FileSizeLimitExceededException : IOException()

  private fun readBoundedBytes(input: java.io.InputStream, maxBytes: Long): ByteArray {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    val output = ByteArrayOutputStream()
    var totalRead = 0L
    while (true) {
      val read = input.read(buffer)
      if (read <= 0) break
      totalRead += read.toLong()
      if (totalRead > maxBytes) {
        throw FileSizeLimitExceededException()
      }
      output.write(buffer, 0, read)
    }
    return output.toByteArray()
  }

  companion object {
    private val ALLOWED_EXPLICIT_JSON_MIME_TYPES = setOf(
      "application/json",
      "text/json",
      "application/vnd.api+json",
    )

    private val ALLOWED_EXPLICIT_ZIP_MIME_TYPES = setOf(
      "application/zip",
      "application/x-zip-compressed",
      "application/x-zip",
      "multipart/x-zip",
    )

    private val AMBIGUOUS_FALLBACK_MIME_TYPES = setOf(
      "text/plain",
      "application/octet-stream",
    )

    fun isSupportedJsonType(displayName: String, mimeType: String?): Boolean {
      val lowerName = displayName.trim().lowercase(Locale.US)
      val hasJsonExt = lowerName.endsWith(".json")
      val hasOtherExtension = lowerName.contains('.') && !hasJsonExt

      val normalizedMime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US)
      return when {
        normalizedMime == null || normalizedMime.isEmpty() -> !hasOtherExtension
        normalizedMime in ALLOWED_EXPLICIT_JSON_MIME_TYPES -> !hasOtherExtension
        normalizedMime in AMBIGUOUS_FALLBACK_MIME_TYPES -> hasJsonExt
        else -> false
      }
    }

    fun isSupportedZipType(displayName: String, mimeType: String?): Boolean {
      val lowerName = displayName.trim().lowercase(Locale.US)
      val hasZipExt = lowerName.endsWith(".zip")
      val hasOtherExtension = lowerName.contains('.') && !hasZipExt

      val normalizedMime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US)
      return when {
        normalizedMime == null || normalizedMime.isEmpty() -> hasZipExt
        normalizedMime in ALLOWED_EXPLICIT_ZIP_MIME_TYPES -> !hasOtherExtension
        normalizedMime in AMBIGUOUS_FALLBACK_MIME_TYPES -> hasZipExt
        else -> false
      }
    }

    fun decodeStrictUtf8(bytes: ByteArray): String {
      val decoder = StandardCharsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
      val text = decoder.decode(ByteBuffer.wrap(bytes)).toString()
      return text.removePrefix("\uFEFF")
    }

    fun sha256Hex(bytes: ByteArray): String {
      val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
      return digest.joinToString(separator = "") { b -> "%02x".format(b) }
    }
  }
}
