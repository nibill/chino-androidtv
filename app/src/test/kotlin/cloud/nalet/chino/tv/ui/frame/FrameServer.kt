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
 * The server of the framed screens' tests: a few titles, a person, one list,
 * a watch history. While [holding], it answers nothing - the screens stay
 * loading - and [release] answers what was asked meanwhile.
 */
internal class FrameServer {
    val titles = (1..8).map { Item(id = "m$it", title = "Harbour Light $it", kind = "movie", year = 2000 + it) }

    @Volatile var holding = false

    private val held = mutableListOf<Pair<String, Array<Any?>>>()

    private fun answer(name: String): Any = when (name) {
        "listItems" -> ItemsPage(titles)
        "listGenres" -> GenresResponse(listOf("Drama", "Comedy"))
        "continueWatching" -> ContinueWatchingResponse(emptyList())
        "getItem" -> titles.first()
        "getPerson" -> PersonDetail(id = "p1", name = "Alex Marlow", items = titles)
        "watched" -> ItemsPage(titles.take(3))
        "getWatchlist", "getLikes" -> UserFlagList(listOf("m1"))
        "getWatchlists" -> WatchlistsResponse(listOf(Watchlist(id = "l1", name = "Watchlist", itemCount = 2, isDefault = true)))
        "getWatchlistDetail" -> WatchlistDetail(id = "l1", name = "Watchlist", isDefault = true, items = listOf("m1", "m2"))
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
            else -> if (holding && args?.lastOrNull() is Continuation<*>) {
                synchronized(held) { held += method.name to args }
                COROUTINE_SUSPENDED
            } else {
                answer(method.name)
            }
        }
    } as ChinoApi

    /** Answers what was asked while it held, each on its caller's dispatcher. */
    fun release() {
        holding = false
        val asked = synchronized(held) { held.toList().also { held.clear() } }
        for ((name, args) in asked) {
            @Suppress("UNCHECKED_CAST")
            (args.last() as Continuation<Any?>).intercepted().resumeWith(runCatching { answer(name) })
        }
    }
}
