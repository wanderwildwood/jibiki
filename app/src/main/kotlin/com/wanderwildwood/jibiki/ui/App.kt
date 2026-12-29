package com.wanderwildwood.jibiki.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.wanderwildwood.jibiki.R
import com.wanderwildwood.jibiki.words.Daily
import com.wanderwildwood.jibiki.words.DailyWord
import com.wanderwildwood.jibiki.words.Dictionary
import com.wanderwildwood.jibiki.words.Forms
import com.wanderwildwood.jibiki.words.Found
import com.wanderwildwood.jibiki.words.Languages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * The whole app: a stack of words read, over the search screen.
 *
 * Reached from the launcher, the stack starts empty and Back from the first word returns to
 * the search field. Reached from Define in another app, it starts with the selection, and
 * Back from that first page goes back to the app it came from ([onExit]).
 *
 * [selection] and [onReplace] are set when the selection came from a field that can be
 * written in: pressing a word then offers to put it there instead.
 */
@Composable
fun DictionaryApp(
    start: String?,
    selection: String? = null,
    onReplace: ((String) -> Unit)? = null,
    onExit: () -> Unit = {},
) {
    val context = LocalContext.current
    // Bumped to open the word list again after it failed: the launcher brings back this same
    // activity (singleTask), so "open the app again" has to mean coming back to it.
    var attempt by remember { mutableStateOf(0) }
    val loading by produceState<Loading>(Loading.Opening(unpacking = false), attempt) {
        value = Loading.Opening(unpacking = false)
        // Asked off the main thread: it opens the file to read its edition.
        if (withContext(Dispatchers.IO) { Dictionary.needsUnpacking(context) }) value = Loading.Opening(unpacking = true)
        // A full disk or a damaged file is said on the screen, not a crash at every start.
        value = withContext(Dispatchers.IO) {
            runCatching { Loading.Ready(Dictionary.open(context)) }.getOrElse { Loading.Failed }
        }
    }
    // The open word list a read failed on, damaged or gone from under the app. It is not
    // used again, so a failure is said as one and not as "not in this dictionary".
    var broken by remember { mutableStateOf<Dictionary?>(null) }
    val ready = (loading as? Loading.Ready)?.dictionary
    val readFailed = ready != null && ready === broken
    val dictionary = ready?.takeIf { it !== broken }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (readFailed || loading == Loading.Failed) attempt++ }
    // Called on the IO thread; its file is put aside there so the next open unpacks afresh.
    fun failedOn(dict: Dictionary) = Dictionary.discard(context, dict)
    var about by rememberSaveable { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var wordOfDay by remember { mutableStateOf(Settings.wordOfDay(context)) }
    // Asked again on every return to the app, which may be left open past midnight.
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { today = LocalDate.now() }
    val stack = rememberSaveable(saver = listSaver()) { mutableStateListOf<String>().apply { start?.let(::add) } }
    var offered by remember { mutableStateOf<String?>(null) }
    val onAbout = { about = true }
    // Each screen keeps where it was scrolled to (and what was typed) while another is on top,
    // so Back lands where the page was left, not at its top.
    val saved = rememberSaveableStateHolder()
    // The last answer to the search box, held out here so that coming Back to the search screen
    // starts from it rather than from an empty list, which would reset the scroll to the top
    // before the new answer arrived.
    var lastSuggested by remember { mutableStateOf(Suggested("", emptyList())) }

    fun back() {
        if (stack.isEmpty() || (start != null && stack.size == 1)) onExit() else {
            saved.removeState(pageKey(stack.size, stack.last()))
            stack.removeAt(stack.lastIndex)
        }
    }
    BackHandler(enabled = stack.isNotEmpty()) { back() }
    BackHandler(enabled = settings) { settings = false }

    val dict = dictionary
    if (about) AboutDialog(onDismiss = { about = false })
    // Held out here, like the last search answer, so coming Back to the search screen has it at once.
    // Null while it is not known yet, which is not the same as there being no word to show.
    val daily by produceState<DailyAnswer?>(null, dict, wordOfDay, today) {
        value = if (dict == null || !wordOfDay) null else withContext(Dispatchers.IO) {
            DailyAnswer(runCatching { DailyWord.on(context, dict, today) }.getOrNull())
        }
    }
    if (settings) {
        SettingsScreen(
            wordOfDay = wordOfDay,
            onWordOfDay = { Settings.setWordOfDay(context, it); wordOfDay = it },
            onBack = { settings = false },
            onAbout = onAbout,
        )
    } else if (dict == null) {
        MessageScreen(
            title = stringResource(R.string.app_name),
            message = if (readFailed) stringResource(R.string.read_failed) else when (val l = loading) {
                Loading.Failed -> stringResource(R.string.unpack_failed)
                is Loading.Opening -> if (l.unpacking) stringResource(R.string.unpacking) else ""
                is Loading.Ready -> ""
            },
            onBack = start?.let { { onExit() } },
            onAbout = onAbout,
        )
    } else if (stack.isEmpty()) saved.SaveableStateProvider("search") {
        var query by rememberSaveable { mutableStateOf("") }
        // The list for the query it was asked about: it is kept on screen while the next one
        // is read, and "nothing matches" is only said once the answer for this query is in.
        val suggested by produceState(lastSuggested, query) {
            val words = withContext(Dispatchers.IO) {
                runCatching { Languages.merged(dict.startingWith(query), Languages.startingWith(context, query)) }.onFailure { failedOn(dict) }.getOrNull()
            }
            if (words == null) broken = dict else {
                value = Suggested(query, words)
                lastSuggested = value
            }
        }
        var recent by remember { mutableStateOf(Recent.list(context)) }
        SearchScreen(
            query = query,
            onQuery = { query = it },
            suggestions = suggested.words,
            answered = suggested.query == query,
            daily = daily?.daily?.takeIf { wordOfDay },
            ready = !wordOfDay || daily != null,
            recent = recent,
            onClearRecent = { Recent.clear(context); recent = emptyList() },
            onLookUp = { stack.add(it) },
            onSettings = { settings = true },
            onAbout = onAbout,
        )
    } else saved.SaveableStateProvider(pageKey(stack.size, stack.last())) {
        val word = stack.last()
        val reading = Forms.reading(word)
        if (reading != Forms.Reading.Word) {
            val message = if (reading == Forms.Reading.Nothing) R.string.no_word else R.string.too_long
            MessageScreen(stringResource(R.string.app_name), stringResource(message), ::back, onAbout)
        } else {
            val page by produceState<Page?>(null, word) {
                val read = withContext(Dispatchers.IO) {
                    runCatching {
                        val found = dict.lookUp(word) + Languages.lookUp(context, word)
                        Page(found, if (found.isEmpty()) nearby(dict, word) else emptyList())
                    }.onFailure { failedOn(dict) }.getOrNull()
                }
                if (read == null) broken = dict else value = read
            }
            // Once per page put on the stack: coming Back to it does not move it to the top of
            // the recent list again. Kept with the page's own saved state.
            var recorded by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(page) {
                val headword = page?.found?.firstOrNull()?.word ?: return@LaunchedEffect
                if (!recorded) { Recent.add(context, headword); recorded = true }
            }
            val p = page
            if (p == null) {
                // Not "not found" while it is still looking: an empty page would say that.
                MessageScreen(Forms.tidy(word), "", ::back, onAbout)
            } else {
                // Only for a word the list does not have, and only with Translate on the phone.
                val translate = remember(word, p.found.isEmpty()) {
                    if (p.found.isEmpty()) TranslateApp.intent(context, Forms.tidy(word)) else null
                }
                // Asked again on the press: Translate may have gone since the page was drawn.
                val onTranslate: (() -> Unit)? = if (translate == null) null else {
                    { TranslateApp.intent(context, Forms.tidy(word))?.let(context::startActivity) }
                }
                WordScreen(
                    title = Forms.tidy(word),
                    found = p.found,
                    near = p.near,
                    onWord = { w -> if (onReplace != null) offered = w else stack.add(w) },
                    onBack = ::back,
                    onAbout = onAbout,
                    onTranslate = onTranslate,
                )
            }
        }
    }

    offered?.let { w ->
        ReplaceDialog(
            word = w,
            selection = selection.orEmpty().trim(),
            onUse = { offered = null; onReplace?.invoke(w) },
            onLookUp = { offered = null; stack.add(w) },
            onDismiss = { offered = null },
        )
    }
}

private data class DailyAnswer(val daily: Daily?)

private data class Suggested(val query: String, val words: List<String>)

/** Which stored screen a word on the stack is: the same word can sit in it twice. */
private fun pageKey(depth: Int, word: String) = "page:$depth:${word.hashCode()}"

/** The word list while it opens, once open, or when it could not be unpacked. */
private sealed interface Loading {
    data class Opening(val unpacking: Boolean) : Loading
    data class Ready(val dictionary: Dictionary) : Loading
    data object Failed : Loading
}

private data class Page(val found: List<Found>, val near: List<String>)

/** For a word not in the list: the words sharing the longest beginning with it. */
private fun nearby(dict: Dictionary, word: String): List<String> {
    val key = Forms.clean(word)
    for (n in key.length - 1 downTo 3) {
        val words = dict.startingWith(key.take(n), limit = 12)
        if (words.isNotEmpty()) return words
    }
    return emptyList()
}

private fun listSaver() = androidx.compose.runtime.saveable.listSaver<SnapshotStateList<String>, String>(
    save = { it.toList() },
    restore = { mutableStateListOf<String>().apply { addAll(it) } },
)

/** The last words looked up, newest first, kept on this phone only. */
object Recent {
    private const val MAX = 30

    fun list(context: Context): List<String> =
        prefs(context).getString("words", "").orEmpty().split('\n').filter { it.isNotEmpty() }

    fun add(context: Context, word: String) {
        val words = (listOf(word) + list(context).filter { it != word }).take(MAX)
        prefs(context).edit().putString("words", words.joinToString("\n")).apply()
    }

    fun clear(context: Context) {
        prefs(context).edit().remove("words").apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences("recent", Context.MODE_PRIVATE)
}
