package com.guildgain.app.ui.feed

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.guildgain.app.core.network.dto.FeedPostDto
import com.guildgain.app.core.network.dto.LikeSummaryDto
import com.guildgain.app.ui.components.GuildAvatar

/** "Liked by You, Sam and 4 others". The server lists the viewer first, then the latest likes. */
fun likedByLine(post: FeedPostDto): String? {
    val names = post.topLikers.mapIndexed { index, person ->
        if (index == 0 && post.likedByMe) "You" else person.displayName
    }
    if (post.likeCount == 0 || names.isEmpty()) return null
    val others = post.likeCount - names.size
    return "Liked by " + when {
        others == 1 -> names.joinToString(", ") + " and 1 other"
        others > 1 -> names.joinToString(", ") + " and $others others"
        else -> names.joinToString(" and ")
    }
}

/** What the post looks like the moment the heart is tapped, before the server answers. */
internal fun FeedPostDto.toggledLike() = copy(
    likedByMe = !likedByMe,
    likeCount = (likeCount + if (likedByMe) -1 else 1).coerceAtLeast(0),
)

internal fun FeedPostDto.with(likes: LikeSummaryDto) =
    copy(likeCount = likes.likeCount, likedByMe = likes.likedByMe, topLikers = likes.topLikers)

/** The "Liked by" line, then the heart and comment counts. */
@Composable
internal fun LikesAndComments(
    post: FeedPostDto,
    onToggleLike: () -> Unit,
    onShowLikers: () -> Unit,
    onComments: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        likedByLine(post)?.let { line ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 40.dp).clickable(onClick = onShowLikers),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                    post.topLikers.forEach {
                        GuildAvatar(name = it.displayName, avatarUrl = it.avatarUrl, size = 22.dp)
                    }
                }
                Text(line, style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onToggleLike, contentPadding = PaddingValues(0.dp)) {
                Icon(
                    if (post.likedByMe) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (post.likedByMe) "Unlike" else "Like",
                    tint = if (post.likedByMe) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                Text("  ${post.likeCount}", color = MaterialTheme.colorScheme.onSurface)
            }
            TextButton(onClick = onComments, contentPadding = PaddingValues(0.dp)) {
                Icon(
                    Icons.Outlined.ChatBubbleOutline,
                    contentDescription = "Comments",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
                Text("  ${post.commentCount}", color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}
