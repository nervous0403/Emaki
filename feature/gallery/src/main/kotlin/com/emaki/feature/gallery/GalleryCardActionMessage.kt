package com.emaki.feature.gallery

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.emaki.core.designsystem.components.FolioToastMessage

/** Result of a gallery card long-press download/favorite action mapped to a temporary toast. */
@Composable
fun galleryCardActionToastMessage(message: GalleryCardMenuMessage): FolioToastMessage {
    val isError = message is GalleryCardMenuMessage.Failed
    val text = when (message) {
        GalleryCardMenuMessage.Enqueued -> stringResource(R.string.detail_download_enqueued)
        GalleryCardMenuMessage.AlreadyQueued -> stringResource(R.string.detail_download_already_queued)
        GalleryCardMenuMessage.Favorited -> stringResource(R.string.card_action_favorited)
        is GalleryCardMenuMessage.Failed ->
            stringResource(R.string.detail_action_failed, stringResource(message.error.messageRes()))
    }
    return FolioToastMessage(
        text = text,
        isError = isError,
        testTag = "card_action_message",
        dismissTag = "card_action_message_dismiss",
        dismissContentDescription = stringResource(R.string.detail_dismiss_message),
    )
}
