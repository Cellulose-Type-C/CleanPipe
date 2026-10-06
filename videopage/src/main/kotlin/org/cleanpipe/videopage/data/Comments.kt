package org.cleanpipe.videopage.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.stream.Description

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
    val repliesPage: Page?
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
            repliesPage = item.replies
        )
    }
}

/** A comment with the replies nested under it. */
internal data class CommentNode(val comment: Comment, val children: List<CommentNode>)

/**
 * YouTube stores replies as one flat list per top-level comment, but people answer each other
 * with "@name ...". Nesting a reply under the latest earlier reply by the person it mentions turns
 * the flat list into the branching conversation it actually is.
 */
internal object CommentThreading {
    /** Levels shown under a top-level comment; deeper answers stay at the last level. */
    const val MAX_REPLY_DEPTH = 3

    fun thread(replies: List<Comment>): List<CommentNode> {
        class MutableNode(val comment: Comment, val depth: Int, val parent: MutableNode?) {
            val children = mutableListOf<MutableNode>()
            fun freeze(): CommentNode = CommentNode(comment, children.map { it.freeze() })
        }

        val roots = mutableListOf<MutableNode>()
        // Latest reply by each author, to attach answers to.
        val latestByAuthor = HashMap<String, MutableNode>()

        for (reply in replies) {
            val mentioned = mentionOf(reply.text)?.let { latestByAuthor[it] }
            // At the depth limit an answer becomes a sibling of the reply it answers.
            val parent = if (mentioned != null && mentioned.depth >= MAX_REPLY_DEPTH) mentioned.parent else mentioned
            val node = MutableNode(reply, (parent?.depth ?: 0) + 1, parent)
            (parent?.children ?: roots).add(node)
            latestByAuthor[normalize(reply.author)] = node
        }
        return roots.map { it.freeze() }
    }

    /** The "@name" a reply starts with, normalised, or null. */
    fun mentionOf(text: String): String? {
        val plain = text.replace(Regex("<[^>]+>"), "").trimStart()
        if (!plain.startsWith("@")) return null
        val handle = plain.drop(1).takeWhile { !it.isWhitespace() && it != ',' && it != ':' }
        return handle.takeIf { it.isNotEmpty() }?.let(::normalize)
    }

    private fun normalize(name: String) = name.trim().removePrefix("@").lowercase()
}
