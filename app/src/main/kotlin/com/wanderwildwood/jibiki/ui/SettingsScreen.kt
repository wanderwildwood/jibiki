package com.wanderwildwood.jibiki.ui

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.mudita.mmd.components.switcher.SwitchMMD
import com.mudita.mmd.components.text.TextMMD
import com.wanderwildwood.jibiki.FilesOpenDocument
import com.wanderwildwood.jibiki.R
import com.wanderwildwood.jibiki.words.Added
import com.wanderwildwood.jibiki.words.Language
import com.wanderwildwood.jibiki.words.Languages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat

/** The word of the day, the languages, and the way to About. */
@Composable
fun SettingsScreen(
    wordOfDay: Boolean,
    onWordOfDay: (Boolean) -> Unit,
    onBack: () -> Unit,
    onAbout: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var languages by remember { mutableStateOf(emptyList<Language>()) }
    var says by rememberSaveable { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    var noBrowser by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { languages = withContext(Dispatchers.IO) { Languages.list(context) } }
    val open = rememberLauncherForActivityResult(FilesOpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            says = null
            val added = withContext(Dispatchers.IO) { Languages.add(context, uri) }
            languages = withContext(Dispatchers.IO) { Languages.list(context) }
            says = when (added) {
                is Added.Done -> null
                Added.NotOne -> R.string.language_not_one
                Added.Failed -> R.string.language_failed
            }
            busy = false
        }
    }
    val noBrowserText = stringResource(R.string.about_no_browser_address, LANGUAGE_FILES)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = { Bar(stringResource(R.string.settings_title), onBack, onAbout) },
    ) { padding ->
        PagedColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 12.dp),
        ) {
            item(key = "top") { Spacer(Modifier.height(8.dp)) }
            item(key = "daily") { SwitchRow(stringResource(R.string.word_of_day), stringResource(R.string.word_of_day_note), wordOfDay, onWordOfDay) }
            item(key = "languages") {
                Column(Modifier.padding(top = 16.dp, bottom = 4.dp)) {
                    TextMMD(text = stringResource(R.string.languages), style = MaterialTheme.typography.bodyMedium)
                    TextMMD(text = stringResource(R.string.languages_note), style = MaterialTheme.typography.labelSmall)
                }
            }
            for (language in languages) item(key = "language:${language.code}") {
                LanguageRow(language) {
                    scope.launch {
                        languages = withContext(Dispatchers.IO) { Languages.remove(context, language); Languages.list(context) }
                    }
                }
            }
            val message = if (busy) R.string.language_adding else says
            if (message != null) item(key = "says") {
                TextMMD(text = stringResource(message), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 12.dp))
            }
            item(key = "get") {
                HouseButton(
                    label = stringResource(R.string.language_get),
                    onClick = { openLink(context, LANGUAGE_FILES, noBrowserText) { noBrowser = it } },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            }
            noBrowser?.let { text -> item(key = "nobrowser") { TextMMD(text = text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp)) } }
            item(key = "open") {
                HouseButton(
                    label = stringResource(R.string.language_open),
                    // Any kind: phones name a .gz file in several ways, and what is not a language says so.
                    onClick = { if (!busy) runCatching { open.launch(arrayOf(ANY_FILE)) } },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                )
            }
        }
    }
}

/** Where the language files are. */
private const val LANGUAGE_FILES = "https://github.com/wanderwildwood/jibiki/releases/tag/languages"

private const val ANY_FILE = "*" + "/" + "*"

/** A language on the phone, and the way to take it off again, which asks once more. */
@Composable
private fun LanguageRow(language: Language, onRemove: () -> Unit) {
    var armed by rememberArmedFlag()
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            TextMMD(text = language.name, style = MaterialTheme.typography.bodyMedium)
            TextMMD(
                text = stringResource(R.string.language_words, NumberFormat.getIntegerInstance().format(language.words)),
                style = MaterialTheme.typography.labelSmall,
            )
        }
        TextMMD(
            text = stringResource(if (armed) R.string.language_remove_again else R.string.language_remove),
            style = MaterialTheme.typography.bodyMedium,
            textDecoration = TextDecoration.Underline,
            modifier = Modifier
                .clickable { if (armed) { armed = false; onRemove() } else armed = true }
                .padding(horizontal = 8.dp, vertical = 14.dp),
        )
    }
}

/** A setting that is on or off: the whole row takes the press. */
@Composable
private fun SwitchRow(title: String, note: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics { role = Role.Switch; toggleableState = ToggleableState(checked) }
            .clickable { onChange(!checked) }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            TextMMD(text = title, style = MaterialTheme.typography.bodyMedium)
            TextMMD(text = note, style = MaterialTheme.typography.labelSmall)
        }
        Spacer(Modifier.width(12.dp))
        SwitchMMD(checked = checked, onCheckedChange = null)
    }
}

/** What the reader has set, kept on this phone only. */
object Settings {
    /** Off until it is turned on. */
    fun wordOfDay(context: Context): Boolean = prefs(context).getBoolean("word_of_day", false)

    fun setWordOfDay(context: Context, on: Boolean) = prefs(context).edit().putBoolean("word_of_day", on).apply()

    private fun prefs(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
}
