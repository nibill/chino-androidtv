package cloud.nalet.chino.tv.ui.frame

import cloud.nalet.chino.tv.data.api.ChinoApi
import cloud.nalet.chino.tv.data.api.ContinueWatchingResponse
import cloud.nalet.chino.tv.data.api.GenresResponse
import cloud.nalet.chino.tv.data.api.PersonDetail
import cloud.nalet.chino.tv.data.api.StreamTokenResponse
import cloud.nalet.chino.tv.data.api.UserFlagList
import cloud.nalet.chino.tv.data.api.Watchlist
import cloud.nalet.chino.tv.data.api.WatchlistDetail
import cloud.nalet.chino.tv.data.api.WatchlistsResponse
import cloud.nalet.chino.tv.data.model.Item
import cloud.nalet.chino.tv.data.model.ItemsPage
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.intrinsics.intercepted

/**
 * The server of the framed screens' tests: a few titles, a person - with a
 * long biography where one is asked for - two lists, a watch history. While [holding], it answers
 * nothing - the screens stay loading - and [release] answers what was asked
 * meanwhile, or fails it - and all asked after - as a server that is away.
 */
internal class FrameServer {
    val titles = (1..8).map { Item(id = "m$it", title = "Harbour Light $it", kind = "movie", year = 2000 + it) }

    @Volatile var holding = false

    /** Away: every ask fails. */
    @Volatile var away = false

    private val held = mutableListOf<Pair<String, Array<Any?>>>()

    /** The person's biography: none, unless a test gives one ([longBiography]). */
    @Volatile var biography: String? = null

    fun longBiography() {
        biography = (1..12).joinToString(" ") {
            "Alex Marlow grew up by the sea and worked on harbour boats before the first film role came, in year $it of a long career."
        }
    }

    private fun answer(name: String, args: Array<Any?>?): Any = when (name) {
        "listItems" -> ItemsPage(titles)
        "listGenres" -> GenresResponse(listOf("Drama", "Comedy"))
        "continueWatching" -> ContinueWatchingResponse(emptyList())
        "getItem" -> titles.first()
        "getPerson" -> PersonDetail(id = "p1", name = "Alex Marlow", biography = biography, items = titles)
        "watched" -> ItemsPage(titles.take(3))
        "getWatchlist", "getLikes" -> UserFlagList(listOf("m1"))
        "getWatchlists" -> WatchlistsResponse(
            listOf(
                Watchlist(id = "l1", name = "Watchlist", itemCount = 2, isDefault = true),
                Watchlist(id = "l2", name = "Weekend", itemCount = 1),
            ),
        )
        "getWatchlistDetail" -> if (args?.firstOrNull() == "l2") {
            WatchlistDetail(id = "l2", name = "Weekend", items = listOf("m3"))
        } else {
            WatchlistDetail(id = "l1", name = "Watchlist", isDefault = true, items = listOf("m1", "m2"))
        }
        "mintStreamToken" -> StreamTokenResponse(token = "t")
        else -> throw java.io.IOException("not asked here")
    }

    val api: ChinoApi = java.lang.reflect.Proxy.newProxyInstance(
        ChinoApi::class.java.classLoader, arrayOf(ChinoApi::class.java),
    ) { _, method, args ->
        when (method.name) {
            "hashCode" -> 0
            "equals" -> false
            "toString" -> "the server"
            else -> {
                val caller = args?.lastOrNull() as? Continuation<*>
                when {
                    caller != null && holding -> {
                        synchronized(held) { held += method.name to args }
                        COROUTINE_SUSPENDED
                    }
                    caller != null && away -> {
                        @Suppress("UNCHECKED_CAST")
                        (caller as Continuation<Any?>).intercepted().resumeWith(Result.failure(java.io.IOException("the server is away")))
                        COROUTINE_SUSPENDED
                    }
                    else -> answer(method.name, args)
                }
            }
        }
    } as ChinoApi

    /** Answers what was asked while it held, each on its caller's
     *  dispatcher - or, where [fails], fails it and is [away] from then on. */
    fun release(fails: Boolean = false) {
        away = fails
        holding = false
        val asked = synchronized(held) { held.toList().also { held.clear() } }
        for ((name, args) in asked) {
            val answer = if (fails) Result.failure(java.io.IOException("the server is away")) else runCatching { answer(name, args) }
            @Suppress("UNCHECKED_CAST")
            (args.last() as Continuation<Any?>).intercepted().resumeWith(answer)
        }
    }
}
