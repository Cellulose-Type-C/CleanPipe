package org.cleanpipe.videopage.data

import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.stream.StreamInfo

// Some services (PeerTube) publish videos on a channel that belongs to an account. The channel is
// what people follow, so it wins over the account wherever both exist.

internal val StreamInfo.channelUrl: String
    get() = subChannelUrl?.takeIf { it.isNotEmpty() } ?: uploaderUrl.orEmpty()

internal val StreamInfo.channelName: String
    get() = subChannelName?.takeIf { it.isNotEmpty() && !subChannelUrl.isNullOrEmpty() } ?: uploaderName.orEmpty()

internal val StreamInfo.channelAvatars: List<Image>
    get() = if (!subChannelUrl.isNullOrEmpty()) subChannelAvatars.orEmpty() else uploaderAvatars.orEmpty()
