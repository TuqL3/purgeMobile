package com.purge.mobile

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * A user-visible message as data: a string or plurals resource name plus its arguments. Plain-JVM code (rules,
 * file operations, planners) returns these so it stays free of Android and the tests assert on keys; the UI
 * turns one into text with [text]. A plurals key takes the count as its first argument.
 * Persisted as [encode]d text; text that is not a known key (a Vietnamese label written by an older version)
 * is shown as it is.
 */
class Msg(val key: String, vararg val args: Any) {
    override fun equals(other: Any?) = other is Msg && key == other.key && args.contentEquals(other.args)
    override fun hashCode() = 31 * key.hashCode() + args.contentHashCode()
    override fun toString() = "Msg($key${args.joinToString("") { ", $it" }})"

    /** `key`, then `\u001f` and a type-tagged value per argument: i/l/s. Only numbers and text persist. */
    fun encode(): String = key + args.joinToString("") {
        "\u001f" + when (it) { is Int -> "i$it"; is Long -> "l$it"; else -> "s" + it.toString().replace("\\", "\\\\").replace("\u001f", "\\u") }
    }

    companion object {
        fun decode(s: String): Msg {
            val p = s.split('\u001f')
            return Msg(p[0], *p.drop(1).map<String, Any> { a ->
                when (a.firstOrNull()) {
                    'i' -> a.drop(1).toIntOrNull() ?: a
                    'l' -> a.drop(1).toLongOrNull() ?: a
                    else -> Regex("""\\(.)""").replace(a.drop(1)) { if (it.groupValues[1] == "u") "\u001f" else it.groupValues[1] }
                }
            }.toTypedArray())
        }
    }
}

/** A failure the UI shows to the user; carries a [Msg] instead of text. */
open class MsgException(val msg: Msg, cause: Throwable? = null) : Exception(msg.key, cause)

/** Resolves a [Msg] from the app's resources (current locale). Nested [Msg] arguments resolve first. */
fun Msg.text(ctx: Context): String {
    val res = ctx.resources
    val a = Array(args.size) { (args[it] as? Msg)?.text(ctx) ?: args[it] }
    val plural = res.getIdentifier(key, "plurals", ctx.packageName)
    if (plural != 0 && a.isNotEmpty()) return res.getQuantityString(plural, (a[0] as Number).toInt(), *a)
    val id = res.getIdentifier(key, "string", ctx.packageName)
    return if (id != 0) res.getString(id, *a) else key
}

@Composable
fun Msg.text(): String = text(LocalContext.current)

/** Message of a failure for the user: its [Msg] if it carries one, else [fallback]. */
fun Throwable.msgOr(fallback: Msg): Msg = (this as? MsgException)?.msg ?: fallback

// Enum names are the resource keys: cat_<NAME>, cat_<NAME>_blurb, safety_<NAME>, safety_<NAME>_explain.
val Category.titleMsg get() = Msg("cat_$name")
val Category.blurbMsg get() = Msg("cat_${name}_blurb")
val Safety.labelMsg get() = Msg("safety_$name")
val Safety.explainMsg get() = Msg("safety_${name}_explain", Trash.KEEP_DAYS)
