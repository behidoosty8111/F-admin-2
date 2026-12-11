package com.example.domain.contentimport

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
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

interface SafJsonFileReader {
  suspend fun readJsonFile(
    uri: Uri,
    maxBytes: Long = ContentPackageContract.MAX_PACKAGE_BYTES,
  ): SafReadResult
}

class AndroidSafJsonFileReader(
  context: Context,
) : SafJsonFileReader {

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
      )
    )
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
