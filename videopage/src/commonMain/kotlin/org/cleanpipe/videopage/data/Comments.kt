package org.cleanpipe.videopage.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.cleanpipe.extractor.NewPipe
import org.cleanpipe.extractor.Page
import org.cleanpipe.extractor.comments.CommentsInfo
import org.cleanpipe.extractor.comments.CommentsInfoItem
import org.cleanpipe.extractor.stream.Description

/** A comment as the page shows it. */
internal data class Comment(
    val id: String,
    val author: String,
    val authorAvatarUrl: String?,
    /** HTML for services that format comments, plain text otherwise. */
    val text: String,
    val isHtml: Boolean,
    val age: String,
    val likes: String?,
    val isPinned: Boolean,
    val isHearted: Boolean,
    val isByUploader: Boolean,
    val replyCount: Int,
    val repliesPage: Page?,
    val isVerified: Boolean = false,
    val hasCreatorReply: Boolean = false,
    val isEdited: Boolean = false
)

internal data class CommentsPage(
    val comments: List<Comment>,
    val nextPage: Page?,
    val disabled: Boolean = false,
    /** Total count reported by the service, or -1 when unknown. */
    val totalCount: Int = -1
)

internal object CommentsRepository {
    suspend fun firstPage(serviceId: Int, url: String): CommentsPage = withContext(Dispatchers.IO) {
        val info = CommentsInfo.getInfo(NewPipe.getService(serviceId), url)
        CommentsPage(
            comments = info.relatedItems.map(::toComment),
            nextPage = info.nextPage,
            disabled = info.isCommentsDisabled,
            totalCount = info.commentsCount
        )
    }

    /** The next page of top-level comments, or a page of replies when [page] is a replies page. */
    suspend fun more(serviceId: Int, url: String, page: Page): CommentsPage = withContext(Dispatchers.IO) {
        val result = CommentsInfo.getMoreItems(NewPipe.getService(serviceId), url, page)
        CommentsPage(result.items.map(::toComment), result.nextPage.takeIf { result.hasNextPage() })
    }

    private fun toComment(item: CommentsInfoItem): Comment {
        val text = item.commentText ?: Description.EMPTY_DESCRIPTION
        return Comment(
            id = item.commentId ?: "${item.uploaderUrl}:${item.textualUploadDate}:${text.content.hashCode()}",
            author = item.uploaderName.orEmpty(),
            authorAvatarUrl = Images.small(item.uploaderAvatars),
            text = text.content.orEmpty(),
            isHtml = text.type == Description.Type.HTML,
            age = item.textualUploadDate.orEmpty(),
            likes = when {
                item.likeCount > 0 -> Formats.compactCount(item.likeCount.toLong())
                !item.textualLikeCount.isNullOrEmpty() -> item.textualLikeCount
                else -> null
            },
            isPinned = item.isPinned,
            isHearted = item.isHeartedByUploader,
            isByUploader = item.isChannelOwner,
            replyCount = item.replyCount,
            repliesPage = item.replies,
            isVerified = item.isUploaderVerified,
            hasCreatorReply = item.hasCreatorReply(),
            isEdited = item.isEdited
        )
    }
}

/** A comment with the replies nested under it. */
internal data class CommentNode(val comment: Comment, val children: List<CommentNode>)

/**
 * YouTube stores replies as one flat list per top-level comment, while commenters target each
 * other with leading "@handle ..." mentions. Reconstructing branches from those mentions turns
 * the flat list into a Reddit-style nested conversation tree.
 */
internal object CommentThreading {
    /** Levels shown under a top-level comment; deeper answers stay siblings at the last level. */
    const val MAX_REPLY_DEPTH = 4

    fun thread(replies: List<Comment>, rootAuthor: String? = null): List<CommentNode> {
        class MutableNode(val comment: Comment, val depth: Int, val parent: MutableNode?) {
            val children = mutableListOf<MutableNode>()
            fun freeze(): CommentNode = CommentNode(comment, children.map { it.freeze() })
        }

        val roots = mutableListOf<MutableNode>()
        // Latest reply by each normalized author handle/name, to attach answers to.
        val latestByAuthor = HashMap<String, MutableNode>()
        val normalizedRoot = rootAuthor?.takeIf { it.isNotBlank() }?.let(::normalize)

        for (reply in replies) {
            val replyAuthor = normalize(reply.author)
            val mentionedHandle = mentionOf(reply.text)
            val target = when {
                mentionedHandle == null -> null
                // Avoid self-nesting when an author posts follow-ups mentioning themselves.
                mentionedHandle == replyAuthor -> null
                // Keep direct replies to the top-level author at depth 1 unless OP already replied inside the thread.
                mentionedHandle == normalizedRoot -> latestByAuthor[mentionedHandle]
                else -> latestByAuthor[mentionedHandle]
            }
            // At the depth limit an answer becomes a sibling of the reply it answers.
            val parent = if (target != null && target.depth >= MAX_REPLY_DEPTH) target.parent else target
            val node = MutableNode(reply, (parent?.depth ?: 0) + 1, parent)
            (parent?.children ?: roots).add(node)
            if (replyAuthor.isNotEmpty()) {
                latestByAuthor[replyAuthor] = node
            }
        }
        return roots.map { it.freeze() }
    }

    /** The leading "@handle" a reply starts with, normalised, or null. */
    fun mentionOf(text: String): String? {
        val plain = text
            .replace(HTML_TAG_REGEX, "")
            .replace("&nbsp;", " ")
            .replace("&#39;", "'")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .trimStart { it.isWhitespace() || it == '\u200B' || it == '\uFEFF' }
        if (!plain.startsWith("@")) return null
        val handle = plain.drop(1).takeWhile {
            !it.isWhitespace() && it != ',' && it != ':' && it != ';' && it != ')' && it != '!' && it != '?'
        }
        return handle.trimEnd('.').takeIf { it.isNotEmpty() }?.let(::normalize)
    }

    private val HTML_TAG_REGEX = Regex("<[^>]+>")

    private fun normalize(name: String) = name.trim().removePrefix("@").lowercase()
}
