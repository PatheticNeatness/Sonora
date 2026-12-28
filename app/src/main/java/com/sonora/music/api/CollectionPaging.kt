package com.sonora.music.api

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException

/** Only return a snapshot after the last page. Home explicitly requests a one-page sample. */
internal suspend fun collectPages(
    initial: AppleResourceListResponse,
    limit: Int,
    maxPages: Int = Int.MAX_VALUE,
    relationship: Boolean = false,
    fetch: suspend (offset: Int) -> AppleResourceListResponse,
): List<AppleResource> {
    val items = initial.data.toMutableList()
    var page = initial
    var total = page.meta.total
    var pages = 1
    while (pages < maxPages) {
        currentCoroutineContext().ensureActive()
        val required = page.next.isNotBlank() || total > items.size
        // Some relationships omit both next and total, even on a full page.
        val probe = total == 0 && (page.data.size >= limit || (relationship && items.isEmpty()))
        if (!required && !probe) break
        val next = try {
            fetch(items.size)
        } catch (error: AppleApiException) {
            // Apple returns 404 for a relationship offset past the last track.
            if (relationship && !required && error.statusCode == 404) break
            throw error
        }
        total = maxOf(total, next.meta.total)
        if (next.data.isEmpty()) {
            if (required || total > items.size || next.next.isNotBlank()) {
                throw IOException("The collection ended before all items were received. Please retry.")
            }
            break
        }
        if (total == 0 && next.next == page.next && next.data == page.data) {
            throw IOException("The server repeated a page. Please retry.")
        }
        items += next.data
        page = next
        pages++
    }
    currentCoroutineContext().ensureActive()
    return items
}

internal fun AppleResource.trackPage(): AppleResourceListResponse {
    val tracks = relationships.tracks
    return AppleResourceListResponse(
        tracks.data, tracks.next, ApplePageMeta(maxOf(attributes.trackCount, tracks.meta.total)),
    )
}
