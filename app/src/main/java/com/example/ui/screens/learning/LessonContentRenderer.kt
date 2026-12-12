package com.example.ui.screens.learning

import android.annotation.SuppressLint
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.TipsAndUpdates
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.components.ObsidianCard
import com.example.core.designsystem.components.StatusPill
import com.example.core.localization.FAdminStrings
import com.example.domain.contentimport.ContentPackageValidator
import com.example.domain.lesson.CalloutKind
import com.example.domain.lesson.ParsedLessonBlock
import com.example.ui.theme.FAdminColors
import com.example.ui.theme.LocalFAdminStrings
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Safely parses inline **bold** and *italic* / _italic_ markers into an [AnnotatedString].
 * Any unmatched markers fall back cleanly as plain characters.
 */
fun parseInlineFormattedText(raw: String): AnnotatedString {
  if (!raw.contains('*') && !raw.contains('_')) {
    return AnnotatedString(raw)
  }
  return buildAnnotatedString {
    var index = 0
    while (index < raw.length) {
      if (raw.startsWith("**", index)) {
        val end = raw.indexOf("**", index + 2)
        if (end > index + 2) {
          withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = FAdminColors.InkPrimary)) {
            append(raw.substring(index + 2, end))
          }
          index = end + 2
          continue
        }
      }
      val ch = raw[index]
      if (ch == '*') {
        val prevIsSpaceOrStart = index == 0 || raw[index - 1].isWhitespace() || !raw[index - 1].isLetterOrDigit()
        val nextIsContent = index + 1 < raw.length && !raw[index + 1].isWhitespace() && raw[index + 1] != '*'
        if (prevIsSpaceOrStart && nextIsContent) {
          val end = raw.indexOf('*', index + 1)
          if (end > index + 1 && !raw[end - 1].isWhitespace()) {
            withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
              append(raw.substring(index + 1, end))
            }
            index = end + 1
            continue
          }
        }
      } else if (ch == '_') {
        val prevAllowsStart = index == 0 || !raw[index - 1].isLetterOrDigit()
        val nextIsContent = index + 1 < raw.length && !raw[index + 1].isWhitespace() && raw[index + 1] != '_'
        if (prevAllowsStart && nextIsContent) {
          var searchFrom = index + 1
          var matchedEnd = -1
          while (searchFrom < raw.length) {
            val candidate = raw.indexOf('_', searchFrom)
            if (candidate == -1) break
            val afterIsBoundary = candidate == raw.lastIndex || !raw[candidate + 1].isLetterOrDigit()
            if (candidate > index + 1 && !raw[candidate - 1].isWhitespace() && afterIsBoundary) {
              matchedEnd = candidate
              break
            }
            searchFrom = candidate + 1
          }
          if (matchedEnd > index + 1) {
            withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
              append(raw.substring(index + 1, matchedEnd))
            }
            index = matchedEnd + 1
            continue
          }
        }
      }
      append(ch)
      index++
    }
  }
}

@Composable
fun LessonContentBlockView(
  block: ParsedLessonBlock,
  modifier: Modifier = Modifier,
) {
  val strings = LocalFAdminStrings.current
  val baseTag = "lesson_block_${block.contentId}"

  when (block) {
    is ParsedLessonBlock.Heading -> HeadingBlockView(block, modifier.testTag(baseTag))
    is ParsedLessonBlock.Paragraph -> ParagraphBlockView(block, modifier.testTag(baseTag))
    is ParsedLessonBlock.BulletList -> ListBlockView(block, modifier.testTag(baseTag))
    is ParsedLessonBlock.Callout -> CalloutBlockView(block, strings, modifier.testTag(baseTag))
    is ParsedLessonBlock.Quote -> QuoteBlockView(block, modifier.testTag(baseTag))
    is ParsedLessonBlock.Example -> ExampleBlockView(block, strings, modifier.testTag(baseTag))
    is ParsedLessonBlock.Steps -> StepsBlockView(block, strings, modifier.testTag(baseTag))
    is ParsedLessonBlock.Table -> TableBlockView(block, modifier.testTag(baseTag))
    is ParsedLessonBlock.LocalImage -> LocalImageBlockView(block, strings, modifier.testTag(baseTag))
    is ParsedLessonBlock.Unsupported -> UnsupportedBlockView(block, strings, modifier.testTag(baseTag))
    is ParsedLessonBlock.Malformed -> MalformedBlockView(block, strings, modifier.testTag(baseTag))
  }
}

@Composable
private fun HeadingBlockView(
  block: ParsedLessonBlock.Heading,
  modifier: Modifier = Modifier,
) {
  val textStyle = when (block.level) {
    1 -> MaterialTheme.typography.headlineSmall
    2 -> MaterialTheme.typography.titleLarge
    else -> MaterialTheme.typography.titleMedium
  }.copy(textDirection = TextDirection.Content)

  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(top = if (block.level <= 2) 8.dp else 4.dp, bottom = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (block.level <= 2) {
      Box(
        modifier = Modifier
          .width(4.dp)
          .height(24.dp)
          .clip(RoundedCornerShape(2.dp))
          .background(FAdminColors.SapphireAccent),
      )
    }
    Text(
      text = parseInlineFormattedText(block.text),
      style = textStyle,
      color = FAdminColors.InkPrimary,
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun ParagraphBlockView(
  block: ParsedLessonBlock.Paragraph,
  modifier: Modifier = Modifier,
) {
  Text(
    text = parseInlineFormattedText(block.text),
    style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
    color = FAdminColors.InkSecondary,
    modifier = modifier
      .fillMaxWidth()
      .padding(vertical = 2.dp),
  )
}

@Composable
private fun ListBlockView(
  block: ParsedLessonBlock.BulletList,
  modifier: Modifier = Modifier,
) {
  ObsidianCard(
    modifier = modifier,
    containerColor = FAdminColors.ObsidianElevated,
    borderColor = FAdminColors.SlateBorderSubtle,
    contentPadding = 14.dp,
  ) {
    if (block.title.isNotBlank()) {
      Text(
        text = parseInlineFormattedText(block.title),
        style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Content),
        color = FAdminColors.InkPrimary,
      )
      Spacer(modifier = Modifier.height(10.dp))
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      block.items.forEachIndexed { index, itemText ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.Top,
        ) {
          if (block.ordered) {
            Box(
              modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(FAdminColors.IndigoContainer),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "${index + 1}",
                style = MaterialTheme.typography.labelSmall,
                color = FAdminColors.SapphireBright,
              )
            }
          } else {
            Box(
              modifier = Modifier
                .padding(top = 8.dp)
                .size(7.dp)
                .clip(CircleShape)
                .background(FAdminColors.SapphireAccent),
            )
          }
          Text(
            text = parseInlineFormattedText(itemText),
            style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
            color = FAdminColors.InkPrimary,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}

@Composable
private fun CalloutBlockView(
  block: ParsedLessonBlock.Callout,
  strings: FAdminStrings,
  modifier: Modifier = Modifier,
) {
  val (accentColor, containerColor, icon, fallbackTitle) = when (block.kind) {
    CalloutKind.WARNING -> QuadTuple(
      FAdminColors.AmberWarning,
      FAdminColors.AmberContainer,
      Icons.Outlined.WarningAmber,
      strings.readerBlockWarningTitle,
    )
    CalloutKind.TIP -> QuadTuple(
      FAdminColors.EmeraldSuccess,
      FAdminColors.EmeraldContainer,
      Icons.Outlined.TipsAndUpdates,
      strings.readerBlockTipTitle,
    )
    CalloutKind.NOTE -> QuadTuple(
      FAdminColors.SapphireAccent,
      FAdminColors.SapphireContainer,
      Icons.Outlined.Info,
      strings.readerBlockNoteTitle,
    )
  }

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = containerColor.copy(alpha = 0.72f),
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.48f)),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = block.title.ifBlank { fallbackTitle },
        tint = accentColor,
        modifier = Modifier.size(22.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = block.title.ifBlank { fallbackTitle },
          style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Content),
          color = accentColor,
        )
        if (block.text.isNotBlank()) {
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = parseInlineFormattedText(block.text),
            style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
            color = FAdminColors.InkPrimary,
          )
        }
      }
    }
  }
}

@Composable
private fun QuoteBlockView(
  block: ParsedLessonBlock.Quote,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = FAdminColors.ObsidianElevated,
    border = BorderStroke(1.dp, FAdminColors.SlateBorderSubtle),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(IntrinsicSize.Min),
    ) {
      Box(
        modifier = Modifier
          .width(4.dp)
          .fillMaxHeight()
          .background(FAdminColors.IndigoPrimary),
      )
      Column(
        modifier = Modifier
          .weight(1f)
          .padding(14.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.FormatQuote,
          contentDescription = null,
          tint = FAdminColors.IndigoPrimary,
          modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = parseInlineFormattedText(block.text),
          style = MaterialTheme.typography.bodyLarge.copy(
            fontStyle = FontStyle.Italic,
            textDirection = TextDirection.Content,
          ),
          color = FAdminColors.InkPrimary,
        )
        if (block.attribution.isNotBlank()) {
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = "— ${block.attribution}",
            style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Content),
            color = FAdminColors.InkSecondary,
          )
        }
      }
    }
  }
}

@Composable
private fun ExampleBlockView(
  block: ParsedLessonBlock.Example,
  strings: FAdminStrings,
  modifier: Modifier = Modifier,
) {
  ObsidianCard(
    modifier = modifier,
    containerColor = FAdminColors.CharcoalContainer,
    borderColor = FAdminColors.IndigoPrimary.copy(alpha = 0.45f),
    contentPadding = 14.dp,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.Lightbulb,
        contentDescription = strings.readerBlockExampleBadge,
        tint = FAdminColors.SapphireAccent,
        modifier = Modifier.size(18.dp),
      )
      StatusPill(
        text = strings.readerBlockExampleBadge,
        accentColor = FAdminColors.SapphireAccent,
        containerColor = FAdminColors.IndigoContainer,
      )
    }
    if (block.title.isNotBlank()) {
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = parseInlineFormattedText(block.title),
        style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Content),
        color = FAdminColors.InkPrimary,
      )
    }
    if (block.text.isNotBlank()) {
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = parseInlineFormattedText(block.text),
        style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
        color = FAdminColors.InkSecondary,
      )
    }
  }
}

@Composable
private fun StepsBlockView(
  block: ParsedLessonBlock.Steps,
  strings: FAdminStrings,
  modifier: Modifier = Modifier,
) {
  ObsidianCard(
    modifier = modifier,
    containerColor = FAdminColors.GraphiteSurface,
    borderColor = FAdminColors.SlateBorder,
    contentPadding = 14.dp,
  ) {
    StatusPill(
      text = block.title.ifBlank { strings.readerBlockStepsBadge },
      accentColor = FAdminColors.SapphireBright,
      containerColor = FAdminColors.IndigoContainer,
    )
    Spacer(modifier = Modifier.height(10.dp))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      block.steps.forEachIndexed { index, stepText ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Box(
            modifier = Modifier
              .size(26.dp)
              .clip(CircleShape)
              .background(FAdminColors.IndigoPrimary),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "${index + 1}",
              style = MaterialTheme.typography.labelMedium,
              color = FAdminColors.InkPrimary,
            )
          }
          Text(
            text = parseInlineFormattedText(stepText),
            style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
            color = FAdminColors.InkPrimary,
            modifier = Modifier
              .weight(1f)
              .padding(top = 2.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun TableBlockView(
  block: ParsedLessonBlock.Table,
  modifier: Modifier = Modifier,
) {
  val columnCount = maxOf(
    block.headers.size,
    block.rows.maxOfOrNull { it.size } ?: 0,
  )
  ObsidianCard(
    modifier = modifier,
    containerColor = FAdminColors.ObsidianElevated,
    borderColor = FAdminColors.SlateBorder,
    contentPadding = 12.dp,
  ) {
    if (block.caption.isNotBlank()) {
      Text(
        text = block.caption,
        style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Content),
        color = FAdminColors.InkPrimary,
      )
      Spacer(modifier = Modifier.height(8.dp))
    }

    val scrollState = rememberScrollState()
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(scrollState)
        .clip(RoundedCornerShape(10.dp))
        .border(1.dp, FAdminColors.SlateBorder, RoundedCornerShape(10.dp)),
    ) {
      if (block.headers.isNotEmpty()) {
        Row(
          modifier = Modifier.background(FAdminColors.CharcoalHigh),
        ) {
          for (col in 0 until columnCount) {
            Text(
              text = block.headers.getOrElse(col) { "" },
              style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Content),
              color = FAdminColors.SapphireAccent,
              modifier = Modifier
                .widthIn(min = 120.dp, max = 220.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            )
          }
        }
      }
      block.rows.forEachIndexed { rowIndex, row ->
        val rowBg = if (rowIndex % 2 == 0) FAdminColors.GraphiteSurface else FAdminColors.ObsidianElevated
        Row(
          modifier = Modifier.background(rowBg),
        ) {
          for (col in 0 until columnCount) {
            Text(
              text = row.getOrElse(col) { "" },
              style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
              color = FAdminColors.InkPrimary,
              modifier = Modifier
                .widthIn(min = 120.dp, max = 220.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            )
          }
        }
      }
    }
  }
}

// block.drawableName is constrained to ^[a-z0-9_]+$ by ContentPackageValidator and falls back to assetPath/BrokenImage.
@SuppressLint("DiscouragedApi")
@Composable
private fun LocalImageBlockView(
  block: ParsedLessonBlock.LocalImage,
  strings: FAdminStrings,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val drawableResId = remember(block.drawableName) {
    if (block.drawableName.isBlank()) 0
    else context.resources.getIdentifier(block.drawableName, "drawable", context.packageName)
  }
  val assetBitmap: ImageBitmap? = remember(block.assetPath, block.assetId, drawableResId) {
    if (drawableResId != 0 || (block.assetPath.isBlank() && block.assetId.isBlank())) {
      null
    } else {
      resolveImportedAssetBitmap(
        context = context,
        assetPath = block.assetPath,
        assetId = block.assetId,
      ) ?: block.assetPath.takeIf {
        it.isNotBlank() && !ContentPackageValidator.hasProhibitedUriOrTraversal(it)
      }?.let { safeRelPath ->
        runCatching {
          context.assets.open(safeRelPath).use { stream ->
            BitmapFactory.decodeStream(stream)?.asImageBitmap()
          }
        }.getOrNull()
      }
    }
  }

  ObsidianCard(
    modifier = modifier,
    containerColor = FAdminColors.ObsidianElevated,
    borderColor = FAdminColors.SlateBorder,
    contentPadding = 12.dp,
  ) {
    when {
      drawableResId != 0 -> {
        Image(
          painter = painterResource(id = drawableResId),
          contentDescription = block.altText.ifBlank { block.caption },
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 160.dp, max = 240.dp)
            .clip(MaterialTheme.shapes.medium)
            .testTag("lesson_image_rendered_${block.contentId}"),
        )
      }
      assetBitmap != null -> {
        Image(
          bitmap = assetBitmap,
          contentDescription = block.altText.ifBlank { block.caption },
          contentScale = ContentScale.Fit,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 140.dp, max = 260.dp)
            .clip(MaterialTheme.shapes.medium)
            .testTag("lesson_image_rendered_${block.contentId}"),
        )
      }
      else -> {
        val assetLabel = block.drawableName
          .ifBlank { block.assetPath }
          .ifBlank { block.assetId }
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(FAdminColors.CharcoalContainer)
            .padding(14.dp)
            .testTag("lesson_image_broken_${block.contentId}"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.BrokenImage,
            contentDescription = block.altText.ifBlank { strings.readerImageUnavailableTitle },
            tint = FAdminColors.InkMuted,
            modifier = Modifier.size(24.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = strings.readerImageUnavailableTitle,
              style = MaterialTheme.typography.titleSmall,
              color = FAdminColors.InkPrimary,
            )
            Text(
              text = assetLabel,
              style = MaterialTheme.typography.bodySmall,
              color = FAdminColors.InkMuted,
            )
          }
        }
      }
    }

    if (block.caption.isNotBlank()) {
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = parseInlineFormattedText(block.caption),
        style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
        color = FAdminColors.InkSecondary,
      )
    }
  }
}

private fun resolveImportedAssetBitmap(
  context: android.content.Context,
  assetPath: String,
  assetId: String,
): ImageBitmap? {
  return runCatching {
    val rootDir = File(context.filesDir, "imported_course_assets").canonicalFile
    val rootPrefix = rootDir.path.let { if (it.endsWith(File.separator)) it else it + File.separator }

    fun findSafeImportedFile(rawRel: String): File? {
      if (rawRel.isBlank() || ContentPackageValidator.hasProhibitedUriOrTraversal(rawRel)) {
        return null
      }
      val normalized = rawRel.trim()
        .removePrefix("assets://")
        .trimStart('/')
        .replace('\\', '/')
      if (normalized.isBlank()) return null
      val candidates = buildList {
        add(File(rootDir, normalized))
        if (!normalized.startsWith("assets/")) {
          add(File(rootDir, "assets/$normalized"))
        }
      }
      return candidates.firstOrNull { candidate ->
        val canonical = candidate.canonicalFile
        canonical.path.startsWith(rootPrefix) && canonical.isFile
      }
    }

    val byPath = findSafeImportedFile(assetPath)
    val resolvedFile = byPath ?: assetId.trim().takeIf { it.isNotEmpty() }?.let { cleanId ->
      val indexFile = File(rootDir, "asset_index.json")
      if (indexFile.canonicalFile.path.startsWith(rootPrefix) && indexFile.isFile) {
        val jsonObj = runCatching {
          Json.parseToJsonElement(indexFile.readText(Charsets.UTF_8)) as? JsonObject
        }.getOrNull()
        val mappedRel = (jsonObj?.get(cleanId) as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        findSafeImportedFile(mappedRel)
      } else {
        null
      }
    }

    resolvedFile?.let { file -> BitmapFactory.decodeFile(file.path)?.asImageBitmap() }
  }.getOrNull()
}

@Composable
private fun UnsupportedBlockView(
  block: ParsedLessonBlock.Unsupported,
  strings: FAdminStrings,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = FAdminColors.AmberContainer.copy(alpha = 0.65f),
    border = BorderStroke(1.dp, FAdminColors.AmberWarning.copy(alpha = 0.55f)),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Icon(
        imageVector = Icons.Outlined.WarningAmber,
        contentDescription = strings.readerUnsupportedBlockTitle,
        tint = FAdminColors.AmberWarning,
        modifier = Modifier.size(20.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = strings.readerUnsupportedBlockTitle,
          style = MaterialTheme.typography.titleSmall,
          color = FAdminColors.AmberWarning,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = strings.readerUnsupportedBlockMessage(block.rawBlockType),
          style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
          color = FAdminColors.InkSecondary,
        )
      }
    }
  }
}

@Composable
private fun MalformedBlockView(
  block: ParsedLessonBlock.Malformed,
  strings: FAdminStrings,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = FAdminColors.CrimsonContainer.copy(alpha = 0.65f),
    border = BorderStroke(1.dp, FAdminColors.CrimsonError.copy(alpha = 0.55f)),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Icon(
        imageVector = Icons.Outlined.ErrorOutline,
        contentDescription = strings.readerMalformedBlockTitle,
        tint = FAdminColors.CrimsonError,
        modifier = Modifier.size(20.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = strings.readerMalformedBlockTitle,
          style = MaterialTheme.typography.titleSmall,
          color = FAdminColors.CrimsonError,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "${block.rawBlockType}: ${block.reason}",
          style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
          color = FAdminColors.InkSecondary,
        )
      }
    }
  }
}

private data class QuadTuple<A, B, C, D>(
  val first: A,
  val second: B,
  val third: C,
  val fourth: D,
)
