package app.upbox.fonts

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.lawnchair.font.FontCache
import com.android.launcher3.R

/**
 * Font name preview backed by the same Fontsource downloader that applies the
 * selected font to the launcher.
 *
 * Downloads are started lazily when the row is composed and are cancelled with
 * the row. The actual request is shared by [UpboxFontsource], so scrolling back
 * and forth does not fetch a font twice, and the UI thread never waits on IO.
 */
@Composable
fun PreviewText(
    font: FontCache.Font,
    text: String,
    modifier: Modifier = Modifier,
) {
    if (font !is FontCache.GoogleFont) {
        Text(text = text, modifier = modifier, fontFamily = font.composeFontFamily)
        return
    }

    val context = LocalContext.current.applicationContext
    val state by produceState<FontsourceResult?>(initialValue = null, font) {
        value = UpboxFontsource.result(
            context,
            font.fontsourceFamilyName,
            font.fontsourceVariantName,
        )
    }

    when (val result = state) {
        null -> Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
            Text(text = text)
            Spacer(Modifier.width(6.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(12.dp),
                strokeWidth = 1.5.dp,
            )
        }

        is FontsourceResult.Loaded -> Text(
            text = text,
            modifier = modifier,
            fontFamily = FontFamily(result.typeface),
        )

        FontsourceResult.Missing -> Text(
            text = markedText(text, stringResource(R.string.upbox_fonts_source_missing)),
            modifier = modifier,
        )

        is FontsourceResult.Failed -> Text(
            text = markedText(text, stringResource(R.string.upbox_fonts_download_failed)),
            modifier = modifier,
        )
    }
}

@Composable
private fun markedText(text: String, marker: String): AnnotatedString {
    val errorColor = MaterialTheme.colorScheme.error
    return buildAnnotatedString {
        append(text)
        append(" · ")
        withStyle(SpanStyle(color = errorColor)) { append(marker) }
    }
}
