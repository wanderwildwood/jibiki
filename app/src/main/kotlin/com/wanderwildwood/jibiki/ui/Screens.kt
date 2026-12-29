package com.wanderwildwood.jibiki.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.lazy.rememberLazyListState
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mudita.mmd.components.buttons.OutlinedButtonMMD
import com.mudita.mmd.components.divider.HorizontalDividerMMD
import com.mudita.mmd.components.text.TextMMD
import com.mudita.mmd.components.text_field.TextFieldMMD
import com.wanderwildwood.jibiki.R
import com.wanderwildwood.jibiki.words.Daily
import com.wanderwildwood.jibiki.words.Entry
import com.wanderwildwood.jibiki.words.Forms
import com.wanderwildwood.jibiki.words.Found
import com.wanderwildwood.jibiki.words.Sense
import com.wanderwildwood.jibiki.words.pronunciation

/** The bar of every screen but the search one: a title, Back where there is somewhere to go back to, and About. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Bar(title: String, onBack: (() -> Unit)?, onAbout: () -> Unit) {
    TopAppBarMMD(
        title = { TextMMD(text = title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = { if (onBack != null) BarButton(Icons.Back, stringResource(R.string.cd_back), onBack) },
        actions = { BarButton(Icons.Info, stringResource(R.string.cd_about), onAbout) },
    )
}

/** A screen with nothing to show yet but a sentence: unpacking, or a selection too long to look up. */
@Composable
fun MessageScreen(title: String, message: String, onBack: (() -> Unit)?, onAbout: () -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = { Bar(title, onBack, onAbout) },
    ) { padding ->
        TextMMD(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(padding).padding(20.dp),
        )
    }
}

/**
 * The home screen: a field to type into, and under it either the words that begin with what
 * has been typed, or, while it is empty, the word of the day (when it is on) and the words
 * looked up lately. Its bar has the way to Settings and to About.
 *
 * Until [ready] the day's word is still being read, and the words looked up lately wait for it:
 * a row put in above a list already drawn is scrolled out of sight, and moves the rest.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    query: String,
    onQuery: (String) -> Unit,
    suggestions: List<String>,
    answered: Boolean,
    daily: Daily?,
    ready: Boolean,
    recent: List<String>,
    onClearRecent: () -> Unit,
    onLookUp: (String) -> Unit,
    onSettings: () -> Unit,
    onAbout: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBarMMD(
                title = { TextMMD(text = stringResource(R.string.app_name), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    BarButton(Icons.Settings, stringResource(R.string.cd_settings), onSettings)
                    // Last, so About is in the same corner as on every other screen.
                    BarButton(Icons.Info, stringResource(R.string.cd_about), onAbout)
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp)) {
                TextFieldMMD(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    placeholder = { TextMMD(text = stringResource(R.string.search_hint), style = MaterialTheme.typography.labelSmall) },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Search,
                    ),
                    keyboardActions = KeyboardActions(onSearch = { if (query.isNotBlank()) onLookUp(query) }),
                    modifier = Modifier.weight(1f).focusRequester(focus).textActions(),
                )
                if (query.isNotEmpty()) BarButton(Icons.Close, stringResource(R.string.cd_clear)) { onQuery("") }
            }
            val words = if (query.isBlank()) recent else suggestions
            // Two lists, not one that changes: a word in both would hold its place on the screen
            // when the field is cleared, with the day's word out of sight above it.
            if (ready || query.isNotBlank()) key(query.isBlank()) { PagedColumn(modifier = Modifier.fillMaxSize(), showCutRow = true) {
                if (query.isBlank() && daily != null) {
                    item(key = "daily") { DailyRow(daily) { onLookUp(daily.word) } }
                }
                // With nothing looked up yet, the screen says there is another way in.
                if (query.isBlank() && recent.isEmpty()) {
                    item(key = "define") {
                        TextMMD(
                            text = stringResource(R.string.search_define),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(20.dp),
                        )
                    }
                }
                if (query.isBlank() && recent.isNotEmpty()) {
                    item(key = "recent") {
                        TextMMD(
                            text = stringResource(R.string.search_recent),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp),
                        )
                    }
                }
                for (word in words) {
                    item(key = "w:$word") { WordRow(word) { onLookUp(word) } }
                }
                if (query.isBlank() && recent.isNotEmpty()) {
                    item(key = "clear") { ClearRow(onClearRecent) }
                }
                if (query.isNotBlank() && answered && suggestions.isEmpty()) {
                    item(key = "nothing") {
                        TextMMD(
                            text = stringResource(R.string.no_word_starts, Forms.tidy(query).ifEmpty { query.trim() }),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(20.dp),
                        )
                    }
                }
            } }
        }
    }
}

/** The word of the day and the start of its first meaning; a press opens its page. */
@Composable
private fun DailyRow(daily: Daily, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
    ) {
        TextMMD(text = stringResource(R.string.word_of_day), style = MaterialTheme.typography.labelSmall)
        TextMMD(
            text = daily.word,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp),
        )
        TextMMD(
            text = daily.meaning,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** "Clear this list", which asks again before it does: it stays armed until the next other touch, Back or leaving. */
@Composable
private fun ClearRow(onClear: () -> Unit) {
    var armed by rememberArmedFlag()
    TextMMD(
        text = stringResource(if (armed) R.string.clear_recent_again else R.string.clear_recent),
        style = MaterialTheme.typography.bodyMedium,
        textDecoration = TextDecoration.Underline,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { if (armed) { armed = false; onClear() } else armed = true }
            .padding(horizontal = 20.dp, vertical = 12.dp),
    )
}

@Composable
private fun WordRow(word: String, onClick: () -> Unit) {
    TextMMD(
        text = word,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    )
}

/**
 * Everything the word list has for one selection. Usually one word; "better" brings "good"
 * and "well" with it, each under its own heading.
 *
 * Every word on the page that is not the one being read about can be pressed, to look it up
 * in turn or, when [onWord] says so, to put it in the other app in place of the selection.
 * A word not found at all can be handed to Translate, when [onTranslate] is given.
 */
@Composable
fun WordScreen(
    title: String,
    found: List<Found>,
    near: List<String>,
    onWord: (String) -> Unit,
    onBack: () -> Unit,
    onAbout: () -> Unit,
    onTranslate: (() -> Unit)? = null,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = { Bar(title, onBack, onAbout) },
    ) { padding ->
        val list = rememberLazyListState()
        val scope = rememberCoroutineScope()
        // Where each word's heading falls in the list, for the line that jumps between them.
        val headings = remember(found) {
            var index = if (found.size > 1) 1 else 0
            found.mapIndexed { i, f ->
                if (i > 0) index++
                val at = index
                index += 1 + f.entries.sumOf { 1 + it.senses.size + if (it.english.isEmpty()) 0 else 1 }
                at
            }
        }
        PagedColumn(state = list, modifier = Modifier.padding(padding).fillMaxSize(), showCutRow = true) {
            if (found.size > 1) {
                // "running" is also a form of "run", and "run" is usually what was meant; it
                // should not sit forty meanings down with nothing to say it is there.
                item(key = "jump") {
                    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)) {
                        WordList(stringResource(R.string.on_this_page), found.map(::jumpName)) { name ->
                            val i = found.indexOfFirst { jumpName(it) == name }
                            scope.launch { list.scrollToItem(headings[i]) }
                        }
                    }
                }
            }
            if (found.isEmpty()) {
                item(key = "none") {
                    Column(Modifier.padding(20.dp)) {
                        TextMMD(text = stringResource(R.string.not_found, title), style = MaterialTheme.typography.bodyMedium)
                        if (near.isNotEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            TextMMD(text = stringResource(R.string.not_found_near), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                for (word in near) item(key = "near:$word") { WordRow(word) { onWord(word) } }
                // After the near words, which are more often what was meant: a typing slip.
                // A button, so it does not read as one more of the near words.
                if (onTranslate != null) item(key = "translate") {
                    HouseButton(
                        label = stringResource(R.string.not_found_translate, title),
                        onClick = onTranslate,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                        maxLines = 3,
                    )
                }
            }
            found.forEachIndexed { i, f ->
                if (i > 0) item(key = "rule:$i") { HorizontalDividerMMD(modifier = Modifier.padding(vertical = 8.dp)) }
                item(key = "head:$i") { Heading(f) }
                f.entries.forEachIndexed { j, entry ->
                    item(key = "pos:$i:$j") { PartOfSpeech(entry) }
                    if (entry.english.isNotEmpty()) item(key = "english:$i:$j") {
                        Column(Modifier.padding(horizontal = 20.dp)) { WordList(stringResource(R.string.in_english), entry.english, onWord) }
                    }
                    entry.senses.forEachIndexed { k, sense ->
                        item(key = "sense:$i:$j:$k") { SenseBlock(k + 1, entry.pos, sense, onWord) }
                    }
                }
            }
        }
    }
}

/** "chat" and "chat (Français)": one page can have the same word in two languages. */
private fun jumpName(found: Found) = if (found.language == null) found.word else "${found.word} (${found.language})"

@Composable
private fun Heading(found: Found) {
    // One spoken form for the heading: the first entry that has one. "Bank" the noun and the
    // verb sound the same; where parts of speech differ ("record"), each says its own below.
    val ipa = found.entries.firstNotNullOfOrNull { pronunciation(it.ipa) }
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
        if (found.language != null) TextMMD(text = found.language, style = MaterialTheme.typography.labelSmall)
        TextMMD(text = found.word, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (ipa != null) TextMMD(text = ipa, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PartOfSpeech(entry: Entry) {
    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp),
    ) {
        TextMMD(
            text = entry.kind ?: stringResource(posName(entry.pos)),
            style = MaterialTheme.typography.titleSmall,
            fontStyle = FontStyle.Italic,
        )
    }
}

private fun posName(pos: String) = when (pos) {
    "n" -> R.string.pos_n
    "v" -> R.string.pos_v
    "a" -> R.string.pos_a
    else -> R.string.pos_r
}

@Composable
private fun SenseBlock(number: Int, pos: String, sense: Sense, onWord: (String) -> Unit) {
    Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp)) {
        TextMMD(
            text = "$number.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(28.dp),
        )
        Column {
            TextMMD(text = sense.definition, style = MaterialTheme.typography.bodyMedium)
            for (example in sense.examples.take(2)) {
                TextMMD(
                    text = "“$example”",
                    style = MaterialTheme.typography.labelSmall,
                    fontStyle = FontStyle.Italic,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            WordList(stringResource(R.string.same), sense.synonyms, onWord)
            WordList(stringResource(R.string.opposite), sense.antonyms, onWord)
            WordList(
                stringResource(if (pos == "a") R.string.near else R.string.kind_of),
                sense.related.take(6),
                onWord,
            )
        }
    }
}

/**
 * A label and a run of words that wrap like a sentence, each one big enough to press on the
 * panel: a link drawn inline at text size is a target a finger cannot find.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordList(label: String, words: List<String>, onWord: (String) -> Unit) {
    if (words.isEmpty()) return
    FlowRow(
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 4.dp),
    ) {
        Box(Modifier.padding(end = 6.dp, top = 8.dp, bottom = 8.dp)) {
            TextMMD(text = "$label:", style = MaterialTheme.typography.labelSmall)
        }
        for (word in words) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(min = 48.dp)
                    .clickable { onWord(word) }
                    .padding(horizontal = 6.dp),
            ) {
                TextMMD(
                    text = word,
                    style = MaterialTheme.typography.bodyMedium,
                    textDecoration = TextDecoration.Underline,
                )
            }
        }
    }
}

/**
 * Pressing a word when the selection came from somewhere it can be written back to: put it
 * there, or read about it first.
 */
@Composable
fun ReplaceDialog(word: String, selection: String, onUse: () -> Unit, onLookUp: () -> Unit, onDismiss: () -> Unit) {
    EInkDialog(onDismiss = onDismiss) {
        OutlinedButtonMMD(onClick = onUse, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            TextMMD(text = stringResource(R.string.replace_use, word, selection), style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButtonMMD(onClick = onLookUp, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            TextMMD(text = stringResource(R.string.replace_look_up, word), style = MaterialTheme.typography.bodySmall)
        }
    }
}
