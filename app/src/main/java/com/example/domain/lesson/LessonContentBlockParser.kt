package com.example.domain.lesson

import com.example.core.localization.AppLanguage
import com.example.data.local.db.entity.LessonContentEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

enum class CalloutKind {
  NOTE,
  TIP,
  WARNING,
}

sealed interface ParsedLessonBlock {
  val contentId: String

  val isValidReadableContent: Boolean
    get() = this !is Unsupported && this !is Malformed

  data class Heading(
    override val contentId: String,
    val level: Int,
    val text: String,
  ) : ParsedLessonBlock

  data class Paragraph(
    override val contentId: String,
    val text: String,
  ) : ParsedLessonBlock

  data class BulletList(
    override val contentId: String,
    val title: String,
    val ordered: Boolean,
    val items: List<String>,
  ) : ParsedLessonBlock

  data class Callout(
    override val contentId: String,
    val kind: CalloutKind,
    val title: String,
    val text: String,
  ) : ParsedLessonBlock

  data class Quote(
    override val contentId: String,
    val text: String,
    val attribution: String,
  ) : ParsedLessonBlock

  data class Example(
    override val contentId: String,
    val title: String,
    val text: String,
  ) : ParsedLessonBlock

  data class Steps(
    override val contentId: String,
    val title: String,
    val steps: List<String>,
  ) : ParsedLessonBlock

  data class Table(
    override val contentId: String,
    val caption: String,
    val headers: List<String>,
    val rows: List<List<String>>,
  ) : ParsedLessonBlock

  data class LocalImage(
    override val contentId: String,
    val assetPath: String,
    val drawableName: String,
    val caption: String,
    val altText: String,
    val assetId: String = "",
    val mimeType: String = "",
  ) : ParsedLessonBlock

  data class Unsupported(
    override val contentId: String,
    val rawBlockType: String,
    val bodyPreview: String,
  ) : ParsedLessonBlock

  data class Malformed(
    override val contentId: String,
    val rawBlockType: String,
    val reason: String,
  ) : ParsedLessonBlock
}

object LessonContentBlockParser {

  private val jsonParser = Json {
    ignoreUnknownKeys = true
    isLenient = true
  }

  fun parseBlocks(
    entities: List<LessonContentEntity>,
    language: AppLanguage,
  ): List<ParsedLessonBlock> {
    return entities
      .sortedWith(compareBy<LessonContentEntity>({ it.sortOrder }, { it.contentId }))
      .map { parseSingleBlock(it, language) }
  }

  fun hasValidReadableContent(blocks: List<ParsedLessonBlock>): Boolean =
    blocks.any { it.isValidReadableContent }

  fun hasValidReadableContentEntities(entities: List<LessonContentEntity>): Boolean {
    if (entities.isEmpty()) return false
    return hasValidReadableContent(parseBlocks(entities, AppLanguage.ENGLISH)) ||
      hasValidReadableContent(parseBlocks(entities, AppLanguage.PERSIAN))
  }

  fun parseChecklistItems(checklistJson: String): List<String> {
    val trimmed = checklistJson.trim()
    if (trimmed.isBlank()) return emptyList()
    return runCatching {
      val array = jsonParser.parseToJsonElement(trimmed) as? JsonArray ?: return emptyList()
      array.mapNotNull { elem ->
        (elem as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
      }
    }.getOrDefault(emptyList())
  }

  fun parseCompletedExerciseIds(completedExercisesJson: String): Set<String> {
    val trimmed = completedExercisesJson.trim()
    if (trimmed.isBlank()) return emptySet()
    return runCatching {
      val array = jsonParser.parseToJsonElement(trimmed) as? JsonArray ?: return emptySet()
      array.mapNotNull { elem ->
        (elem as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
      }.toSet()
    }.getOrDefault(emptySet())
  }

  fun encodeCompletedExerciseIds(ids: Set<String>): String {
    val sorted = ids.filter { it.isNotBlank() }.sorted()
    return Json.encodeToString(kotlinx.serialization.builtins.ListSerializer(kotlinx.serialization.serializer<String>()), sorted)
  }

  fun parseSingleBlock(
    entity: LessonContentEntity,
    language: AppLanguage,
  ): ParsedLessonBlock {
    val normalizedType = entity.blockType.trim().lowercase()
    val usePersian = language == AppLanguage.PERSIAN
    val body = if (usePersian) {
      entity.bodyTextFa.trim().ifBlank { entity.bodyText.trim() }
    } else {
      entity.bodyText.trim().ifBlank { entity.bodyTextFa.trim() }
    }

    val metadataResult = parseMetadataObject(entity.metadataJson)
    if (metadataResult.isFailure) {
      return ParsedLessonBlock.Malformed(
        contentId = entity.contentId,
        rawBlockType = entity.blockType,
        reason = "Invalid metadata JSON",
      )
    }
    val meta = metadataResult.getOrNull()

    return when (normalizedType) {
      "heading", "h1", "h2", "subheading", "h3", "h4" -> {
        val defaultLevel = when (normalizedType) {
          "h1" -> 1
          "h2", "heading" -> 2
          else -> 3
        }
        val level = (meta?.int("level") ?: defaultLevel).coerceIn(1, 4)
        val text = body.ifBlank { localizedMetaString(meta, "title", usePersian) }
        if (text.isBlank()) {
          ParsedLessonBlock.Malformed(entity.contentId, entity.blockType, "Empty heading text")
        } else {
          ParsedLessonBlock.Heading(entity.contentId, level, text)
        }
      }

      "paragraph", "text", "body", "intro" -> {
        if (body.isBlank()) {
          ParsedLessonBlock.Malformed(entity.contentId, entity.blockType, "Empty paragraph text")
        } else {
          ParsedLessonBlock.Paragraph(entity.contentId, body)
        }
      }

      "unordered_list", "bullet_list", "list", "bullets", "ordered_list", "numbered_list" -> {
        val ordered = normalizedType == "ordered_list" ||
          normalizedType == "numbered_list" ||
          meta?.string("ordered")?.equals("true", ignoreCase = true) == true
        val title = localizedMetaString(meta, "title", usePersian)
        val items = localizedMetaStringList(meta, "items", usePersian)
          .ifEmpty { parseDelimitedLines(body, stripNumbering = ordered) }
        if (items.isEmpty()) {
          ParsedLessonBlock.Malformed(entity.contentId, entity.blockType, "Empty list items")
        } else {
          ParsedLessonBlock.BulletList(entity.contentId, title, ordered, items)
        }
      }

      "important_note", "note", "callout", "tip", "warning", "caution" -> {
        val kind = when (normalizedType) {
          "warning", "caution" -> CalloutKind.WARNING
          "tip" -> CalloutKind.TIP
          else -> when (meta?.string("kind")?.lowercase()) {
            "warning", "caution" -> CalloutKind.WARNING
            "tip" -> CalloutKind.TIP
            else -> CalloutKind.NOTE
          }
        }
        val title = localizedMetaString(meta, "title", usePersian)
        if (body.isBlank() && title.isBlank()) {
          ParsedLessonBlock.Malformed(entity.contentId, entity.blockType, "Empty callout content")
        } else {
          ParsedLessonBlock.Callout(entity.contentId, kind, title, body)
        }
      }

      "quote", "blockquote" -> {
        val attribution = localizedMetaString(meta, "attribution", usePersian)
          .ifBlank { localizedMetaString(meta, "author", usePersian) }
        if (body.isBlank()) {
          ParsedLessonBlock.Malformed(entity.contentId, entity.blockType, "Empty quote text")
        } else {
          ParsedLessonBlock.Quote(entity.contentId, body, attribution)
        }
      }

      "example", "case_study" -> {
        val title = localizedMetaString(meta, "title", usePersian)
        if (body.isBlank() && title.isBlank()) {
          ParsedLessonBlock.Malformed(entity.contentId, entity.blockType, "Empty example content")
        } else {
          ParsedLessonBlock.Example(entity.contentId, title, body)
        }
      }

      "steps", "step_by_step", "instructions" -> {
        val title = localizedMetaString(meta, "title", usePersian)
        val steps = localizedMetaStringList(meta, "steps", usePersian)
          .ifEmpty { parseDelimitedLines(body, stripNumbering = true) }
        if (steps.isEmpty()) {
          ParsedLessonBlock.Malformed(entity.contentId, entity.blockType, "Empty step instructions")
        } else {
          ParsedLessonBlock.Steps(entity.contentId, title, steps)
        }
      }

      "table" -> {
        parseTableBlock(entity.contentId, entity.blockType, body, meta, usePersian)
      }

      "image", "asset_image", "diagram" -> {
        parseImageBlock(entity.contentId, entity.blockType, body, meta, usePersian)
      }

      else -> {
        ParsedLessonBlock.Unsupported(
          contentId = entity.contentId,
          rawBlockType = entity.blockType.ifBlank { "unknown" },
          bodyPreview = body,
        )
      }
    }
  }

  private fun parseTableBlock(
    contentId: String,
    rawBlockType: String,
    body: String,
    meta: JsonObject?,
    usePersian: Boolean,
  ): ParsedLessonBlock {
    val caption = localizedMetaString(meta, "caption", usePersian)
      .ifBlank { localizedMetaString(meta, "title", usePersian) }

    val metaHeaders = localizedMetaStringList(meta, "headers", usePersian)
    val metaRows = localizedMetaRows(meta, "rows", usePersian)

    if (metaHeaders.isNotEmpty() || metaRows.isNotEmpty()) {
      if (metaRows.isEmpty() && metaHeaders.isEmpty()) {
        return ParsedLessonBlock.Malformed(contentId, rawBlockType, "Empty table data")
      }
      return ParsedLessonBlock.Table(
        contentId = contentId,
        caption = caption,
        headers = metaHeaders,
        rows = metaRows,
      )
    }

    // Fallback: parse pipe-separated rows from bodyText (e.g., "Col A | Col B\nVal 1 | Val 2")
    val lines = body.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.isEmpty()) {
      return ParsedLessonBlock.Malformed(contentId, rawBlockType, "Empty table content")
    }
    val parsedRows = lines
      .filterNot { line -> line.all { it == '|' || it == '-' || it == ':' || it == ' ' } }
      .map { line ->
        line.trim('|').split('|').map { it.trim() }
      }
      .filter { cells -> cells.any { it.isNotBlank() } }

    if (parsedRows.isEmpty()) {
      return ParsedLessonBlock.Malformed(contentId, rawBlockType, "Malformed table rows")
    }
    val headers = if (parsedRows.size > 1) parsedRows.first() else emptyList()
    val rows = if (parsedRows.size > 1) parsedRows.drop(1) else parsedRows
    return ParsedLessonBlock.Table(
      contentId = contentId,
      caption = caption,
      headers = headers,
      rows = rows,
    )
  }

  private fun parseImageBlock(
    contentId: String,
    rawBlockType: String,
    body: String,
    meta: JsonObject?,
    usePersian: Boolean,
  ): ParsedLessonBlock {
    val assetId = meta?.string("asset_id")
      ?.ifBlank { meta.string("assetId") }
      .orEmpty()

    val mimeType = meta?.string("mime_type")
      ?.ifBlank { meta.string("mimeType") }
      .orEmpty()

    val assetPath = meta?.string("asset_path")
      ?.ifBlank { meta.string("assetPath") }
      ?.ifBlank { meta.string("path") }
      ?.ifBlank { meta.string("src") }
      ?.ifBlank { body }
      ?: body

    val drawableName = meta?.string("drawable")
      ?.ifBlank { meta.string("drawable_name") }
      .orEmpty()

    val caption = localizedMetaString(meta, "caption", usePersian)
      .ifBlank { if (body != assetPath) body else "" }
    val altText = localizedMetaString(meta, "alt", usePersian)
      .ifBlank { localizedMetaString(meta, "alt_text", usePersian) }
      .ifBlank { caption }

    val lowerAsset = assetPath.trim().lowercase()
    val hasUnsafeSchemeOrPath = lowerAsset.startsWith("http://") ||
      lowerAsset.startsWith("https://") ||
      lowerAsset.startsWith("ftp://") ||
      lowerAsset.startsWith("file://") ||
      lowerAsset.startsWith("content://") ||
      lowerAsset.startsWith("javascript:") ||
      lowerAsset.startsWith("data:") ||
      assetPath.contains("..") ||
      assetPath.contains("\\") ||
      assetPath.trim().startsWith("/") ||
      assetId.contains("..") ||
      assetId.contains("/") ||
      assetId.contains("\\")
    if (hasUnsafeSchemeOrPath) {
      return ParsedLessonBlock.Malformed(
        contentId = contentId,
        rawBlockType = rawBlockType,
        reason = "Remote or unsafe asset references are not permitted in offline mode",
      )
    }

    if (assetPath.isBlank() && assetId.isBlank() && drawableName.isBlank()) {
      return ParsedLessonBlock.Malformed(
        contentId = contentId,
        rawBlockType = rawBlockType,
        reason = "Missing local image asset or drawable reference",
      )
    }

    return ParsedLessonBlock.LocalImage(
      contentId = contentId,
      assetPath = assetPath.removePrefix("assets://").trimStart('/'),
      drawableName = drawableName.trim(),
      caption = caption,
      altText = altText,
      assetId = assetId.trim(),
      mimeType = mimeType.trim(),
    )
  }

  private fun parseDelimitedLines(raw: String, stripNumbering: Boolean): List<String> {
    if (raw.isBlank()) return emptyList()
    return raw.lines()
      .map { line ->
        var cleaned = line.trim()
          .removePrefix("- ")
          .removePrefix("* ")
          .removePrefix("• ")
          .trim()
        if (stripNumbering) {
          cleaned = cleaned.replace(Regex("^\\d+[.)]\\s+"), "").trim()
        }
        cleaned
      }
      .filter { it.isNotBlank() }
  }

  private fun parseMetadataObject(rawJson: String): Result<JsonObject?> {
    val trimmed = rawJson.trim()
    if (trimmed.isBlank()) return Result.success(null)
    return runCatching {
      val element = jsonParser.parseToJsonElement(trimmed)
      element as? JsonObject ?: error("Metadata root is not a JSON object")
    }
  }

  private fun localizedMetaString(meta: JsonObject?, baseKey: String, usePersian: Boolean): String {
    if (meta == null) return ""
    val primary = meta.string(baseKey)
    val persian = meta.string("${baseKey}_fa").ifBlank { meta.string("${baseKey}Fa") }
    return if (usePersian) persian.ifBlank { primary } else primary.ifBlank { persian }
  }

  private fun localizedMetaStringList(
    meta: JsonObject?,
    baseKey: String,
    usePersian: Boolean,
  ): List<String> {
    if (meta == null) return emptyList()
    val primary = meta.stringList(baseKey)
    val persian = meta.stringList("${baseKey}_fa").ifEmpty { meta.stringList("${baseKey}Fa") }
    return if (usePersian) persian.ifEmpty { primary } else primary.ifEmpty { persian }
  }

  private fun localizedMetaRows(
    meta: JsonObject?,
    baseKey: String,
    usePersian: Boolean,
  ): List<List<String>> {
    if (meta == null) return emptyList()
    val primary = meta.rowsList(baseKey)
    val persian = meta.rowsList("${baseKey}_fa").ifEmpty { meta.rowsList("${baseKey}Fa") }
    return if (usePersian) persian.ifEmpty { primary } else primary.ifEmpty { persian }
  }

  private fun JsonObject.string(key: String): String =
    (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

  private fun JsonObject.int(key: String): Int? =
    (this[key] as? JsonPrimitive)?.intOrNull

  private fun JsonObject.stringList(key: String): List<String> {
    val arr = this[key] as? JsonArray ?: return emptyList()
    return arr.mapNotNull { elem ->
      (elem as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    }
  }

  private fun JsonObject.rowsList(key: String): List<List<String>> {
    val arr = this[key] as? JsonArray ?: return emptyList()
    return arr.mapNotNull { rowElem ->
      val rowArr = rowElem as? JsonArray ?: return@mapNotNull null
      rowArr.map { cell ->
        (cell as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
      }
    }.filter { it.isNotEmpty() }
  }
}
