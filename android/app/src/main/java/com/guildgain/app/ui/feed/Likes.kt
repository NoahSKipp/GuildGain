package com.guildgain.app.ui.feed

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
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
            CountButton(
                if (post.likedByMe) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                description = if (post.likedByMe) "Unlike" else "Like",
                tint = if (post.likedByMe) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                count = post.likeCount,
                onClick = onToggleLike,
            )
            CountButton(
                Icons.Outlined.ChatBubbleOutline,
                description = "Comments",
                tint = MaterialTheme.colorScheme.onSurface,
                count = post.commentCount,
                onClick = onComments,
            )
        }
    }
}

/** An icon and its count, exactly as wide as they are, so they line up with the text above. */
@Composable
private fun CountButton(icon: ImageVector, description: String, tint: Color, count: Int, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = description, tint = tint)
        Text("$count", style = MaterialTheme.typography.labelLarge)
    }
}
