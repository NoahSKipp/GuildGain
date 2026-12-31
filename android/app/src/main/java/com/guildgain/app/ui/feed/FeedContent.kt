package com.guildgain.app.ui.feed

import com.guildgain.app.ui.components.AppCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.guildgain.app.core.network.dto.FeedPostDto
import com.guildgain.app.core.prefs.UnitSystem
import com.guildgain.app.ui.components.EmptyStateCard
import com.guildgain.app.ui.components.GuildAvatar
import com.guildgain.app.ui.components.resolveAvatarUrl
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun LazyListScope.feedItems(
    state: FeedUiState,
    onOpenPost: (String) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onToggleLike: (String) -> Unit,
    unitSystem: UnitSystem,
) {
    val side = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
    when {
        state.hidden -> item { EmptyStateCard("Guild board is turned off in Settings", "Turn it on to see posts.", side) }
        state.posts.isEmpty() && state.loading -> item { Spinner() }
        state.posts.isEmpty() && state.error != null -> item {
            EmptyStateCard("Couldn't load the feed", state.error, side, "Retry", onRetry)
        }
        state.posts.isEmpty() -> item {
            EmptyStateCard("No posts from your guilds yet", "Finish a challenge day to post the first one.", side)
        }
        else -> {
            items(state.posts, key = { it.id }) { post ->
                FeedEntry(post, unitSystem, { onOpenPost(post.id) }, { onToggleLike(post.id) })
            }
            if (state.error != null) {
                item { EmptyStateCard("Couldn't load posts", state.error, side, "Retry", onRetry) }
            } else if (state.nextCursor != null) {
                // Reaching this row is what asks for the next page.
                item(key = "older-${state.nextCursor}") {
                    LaunchedEffect(state.nextCursor) { onLoadMore() }
                    Spinner()
                }
            }
        }
    }
}

@Composable
private fun Spinner() {
    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(28.dp))
    }
}

/** One post, as an outlined card. */
@Composable
private fun FeedEntry(
    post: FeedPostDto,
    unitSystem: UnitSystem,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
) {
    AppCard(
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
        padding = 0.dp,
        onClick = onClick,
    ) {
        FeedPostBody(post, unitSystem, Modifier.padding(top = 14.dp))
        // The full list of likers and the comments live on the post itself.
        LikesAndComments(
            post,
            onToggleLike = onToggleLike,
            onShowLikers = onClick,
            onComments = onClick,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
}

/** Member, then their note and photo if given, then the challenge graphic. */
@Composable
internal fun FeedPostBody(post: FeedPostDto, unitSystem: UnitSystem, modifier: Modifier = Modifier) {
    val inset = Modifier.padding(horizontal = 16.dp)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            inset,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GuildAvatar(name = post.author.username, avatarUrl = post.author.avatarUrl, size = 36.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    post.author.username,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${post.guild.name} · ${formatPostDay(post.localDate)}, ${formatClock(post.createdAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        post.text?.let { Text(it, inset, style = MaterialTheme.typography.bodyLarge) }
        post.imageUrl?.let {
            AsyncImage(
                model = resolveAvatarUrl(it),
                contentDescription = "Post photo",
                contentScale = ContentScale.Crop,
                modifier = inset.fillMaxWidth().heightIn(max = 360.dp).clip(MaterialTheme.shapes.small),
            )
        }
        ChallengeGraphic(post, unitSystem, inset.clip(MaterialTheme.shapes.small))
    }
}

private val DAY = DateTimeFormatter.ofPattern("MMM d", Locale.US)
private val DAY_WITH_YEAR = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
private val CLOCK = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

private fun formatPostDay(localDate: String): String {
    val day = runCatching { LocalDate.parse(localDate) }.getOrNull() ?: return localDate
    return when (day) {
        LocalDate.now() -> "Today"
        LocalDate.now().minusDays(1) -> "Yesterday"
        else -> {
            day.format(if (day.year == LocalDate.now().year) DAY else DAY_WITH_YEAR)
        }
    }
}

internal fun formatClock(iso: String): String = runCatching {
    Instant.parse(iso).atZone(ZoneId.systemDefault()).format(CLOCK)
}.getOrDefault("")
