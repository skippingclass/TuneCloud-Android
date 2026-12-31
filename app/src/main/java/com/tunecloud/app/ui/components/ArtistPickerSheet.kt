package com.tunecloud.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tunecloud.app.R
import com.tunecloud.app.domain.model.ArtistRef
import com.tunecloud.app.ui.theme.LocalHairlineBorder
import com.tunecloud.app.ui.theme.tr

private val ARTIST_DELIMITER_REGEX = Regex(
    """(?:\s*[,;]\s*|\s+(?:feat\.?|ft\.?|featuring|vs\.?)\s+)""",
    RegexOption.IGNORE_CASE,
)

/**
 * Port of TuneCloud's `ArtistLinks.jsx` multi-artist parser.
 * Protects explicit artist names containing commas (e.g. "Tyler, The Creator"),
 * splits collab strings (`Kai Angel, 9mice`, `Artist A feat. Artist B`, etc.),
 * and attaches known artist IDs from OpenSubsonic `artists` refs.
 */
fun resolveArtistChoices(
    artistText: String,
    primaryArtistId: String?,
    knownRefs: List<ArtistRef> = emptyList(),
): List<ArtistRef> {
    val text = artistText.trim()
    if (text.isEmpty()) {
        return knownRefs.filter { it.name.isNotBlank() }
    }

    // If the entire credit string matches a single known artist name (e.g. "Tyler, The Creator"), keep intact
    val wholeMatch = knownRefs.firstOrNull { it.name.trim().equals(text, ignoreCase = true) }
    if (wholeMatch != null && knownRefs.size <= 1) {
        return listOf(wholeMatch.copy(id = wholeMatch.id ?: primaryArtistId))
    }

    // Protect known compound names that contain a delimiter
    val protectedNames = knownRefs
        .map { it.name.trim() }
        .filter { it.isNotEmpty() && ARTIST_DELIMITER_REGEX.containsMatchIn(it) }
        .distinctBy { it.lowercase() }
        .sortedByDescending { it.length }

    val rawNames: List<String> = if (protectedNames.isEmpty()) {
        text.split(ARTIST_DELIMITER_REGEX)
    } else {
        val placeholders = mutableListOf<String>()
        var masked = text
        for (compound in protectedNames) {
            val regex = Regex(Regex.escape(compound), RegexOption.IGNORE_CASE)
            masked = regex.replace(masked) { match ->
                val idx = placeholders.size
                placeholders += match.value
                "\uE000$idx\uE001"
            }
        }
        masked.split(ARTIST_DELIMITER_REGEX).map { part ->
            Regex("\uE000(\\d+)\uE001").replace(part) { m ->
                val idx = m.groupValues[1].toIntOrNull()
                if (idx != null && idx in placeholders.indices) placeholders[idx] else m.value
            }
        }
    }

    val seen = HashSet<String>()
    val out = mutableListOf<ArtistRef>()
    rawNames.forEachIndexed { index, raw ->
        val clean = raw.trim()
        if (clean.isEmpty()) return@forEachIndexed
        val key = clean.lowercase()
        if (!seen.add(key)) return@forEachIndexed
        val matched = knownRefs.firstOrNull { it.name.trim().equals(clean, ignoreCase = true) }
        val id = matched?.id ?: if (index == 0) primaryArtistId else null
        out += ArtistRef(id = id, name = clean)
    }

    // Merge any additional explicit OpenSubsonic refs not already in the display string
    for (ref in knownRefs) {
        val clean = ref.name.trim()
        if (clean.isEmpty()) continue
        if (seen.add(clean.lowercase())) {
            out += ref.copy(name = clean)
        }
    }

    return out
}

@Composable
fun ArtistPickerBottomSheet(
    artists: List<ArtistRef>,
    coverUrlProvider: (String?) -> String?,
    onSelect: (ArtistRef) -> Unit,
    onDismiss: () -> Unit,
) {
    val hairline = LocalHairlineBorder.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = TuneCloudSheetShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { TuneCloudSheetDragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = tr(R.string.artists_picker_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(horizontal = 6.dp),
            )
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(0.8.dp, hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    artists.forEachIndexed { idx, ref ->
                        val artId = ref.id?.let { "ar-$it" }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onDismiss()
                                    onSelect(ref)
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                border = BorderStroke(0.7.dp, hairline),
                            ) {
                                CoverArtwork(
                                    coverArtId = artId,
                                    coverArtUrl = coverUrlProvider(artId),
                                    contentDescription = ref.name,
                                    shape = CircleShape,
                                    sizePx = 220,
                                    fallback = ArtworkFallback.ARTIST,
                                    modifier = Modifier.size(46.dp),
                                )
                            }
                            Text(
                                text = ref.name,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            )
                        }
                        if (idx < artists.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 74.dp, end = 16.dp),
                                thickness = 0.6.dp,
                                color = hairline.copy(alpha = 0.65f),
                            )
                        }
                    }
                }
            }
        }
    }
}
