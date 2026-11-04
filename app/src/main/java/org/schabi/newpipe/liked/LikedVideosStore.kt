package org.schabi.newpipe.liked

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.cleanpipe.videopage.ReactionGateway
import org.cleanpipe.videopage.VideoReaction

/**
 * Keeps the user's likes and dislikes in the app's preferences.
 *
 * A reaction belongs to one video of one service, so the key is built from both. The store is
 * shared by every video page, and its state changes as soon as a reaction is set, before the
 * preference write has finished.
 */
class LikedVideosStore private constructor(context: Context) : ReactionGateway {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val reactions = MutableStateFlow(load())
    private val lock = Any()

    override fun observe(serviceId: Int, url: String): Flow<VideoReaction> = reactions
        .map { it[key(serviceId, url)] ?: VideoReaction.NONE }
        .distinctUntilChanged()

    override fun set(serviceId: Int, url: String, reaction: VideoReaction) {
        val key = key(serviceId, url)
        synchronized(lock) {
            val current = reactions.value
            if (current[key] == reaction) return
            reactions.value = if (reaction == VideoReaction.NONE) {
                current - key
            } else {
                current + (key to reaction)
            }
            val editor = preferences.edit()
            if (reaction == VideoReaction.NONE) {
                editor.remove(key)
            } else {
                editor.putString(key, reaction.name)
            }
            editor.apply()
        }
    }

    private fun load(): Map<String, VideoReaction> = buildMap {
        for ((key, value) in preferences.all) {
            val reaction = when (value) {
                VideoReaction.LIKE.name -> VideoReaction.LIKE
                VideoReaction.DISLIKE.name -> VideoReaction.DISLIKE
                else -> null
            }
            if (reaction != null) put(key, reaction)
        }
    }

    private fun key(serviceId: Int, url: String) = "$serviceId|$url"

    companion object {
        private const val PREFERENCES_NAME = "cleanpipe_video_reactions"

        @Volatile
        private var instance: LikedVideosStore? = null

        @JvmStatic
        fun get(context: Context): LikedVideosStore = instance ?: synchronized(this) {
            instance ?: LikedVideosStore(context).also { instance = it }
        }
    }
}
