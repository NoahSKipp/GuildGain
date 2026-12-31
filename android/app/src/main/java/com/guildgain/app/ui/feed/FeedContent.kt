package com.guildgain.app.ui.feed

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import com.guildgain.app.ui.components.HairlineSectionCard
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
                Box(side) {
                    FeedCard(post, unitSystem, { onOpenPost(post.id) }, { onToggleLike(post.id) })
                }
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

@Composable
private fun FeedCard(
    post: FeedPostDto,
    unitSystem: UnitSystem,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
) {
    Surface(onClick = onClick, shape = RoundedCornerShape(10.dp)) {
        HairlineSectionCard {
            Column {
                FeedPostBody(post, unitSystem, Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp))
                // The full list of likers and the comments live on the post itself.
                LikesAndComments(
                    post,
                    onToggleLike = onToggleLike,
                    onShowLikers = onClick,
                    onComments = onClick,
                    modifier = Modifier.padding(horizontal = 16.dp).padding(top = 4.dp),
                )
            }
        }
    }
}

/** Member, guild, day, challenge, total, session count, then the note and photo if given. */
@Composable
internal fun FeedPostBody(post: FeedPostDto, unitSystem: UnitSystem, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GuildAvatar(name = post.author.displayName, avatarUrl = post.author.avatarUrl, size = 36.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    post.author.displayName,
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
        Column {
            Text(
                post.competition.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                formatTotals(post.totals, post.competition.unitLabel, unitSystem),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                formatSessionCount(post.sessionCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        post.text?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        post.imageUrl?.let {
            AsyncImage(
                model = resolveAvatarUrl(it),
                contentDescription = "Post photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .clip(RoundedCornerShape(10.dp)),
            )
        }
    }
}

private fun formatPostDay(localDate: String): String {
    val day = runCatching { LocalDate.parse(localDate) }.getOrNull() ?: return localDate
    return when (day) {
        LocalDate.now() -> "Today"
        LocalDate.now().minusDays(1) -> "Yesterday"
        else -> {
            val pattern = if (day.year == LocalDate.now().year) "MMM d" else "MMM d, yyyy"
            day.format(DateTimeFormatter.ofPattern(pattern, Locale.US))
        }
    }
}

internal fun formatClock(iso: String): String = runCatching {
    Instant.parse(iso).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))
}.getOrDefault("")
