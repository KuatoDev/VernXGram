package id.vern.zetagram.feature.dialog.store

import org.junit.Assert.*
import org.junit.Test
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.UploadItem
import id.vern.zetagram.feature.dialog.DialogStore

class MediaSendOptionsTest {
    private val photo = UploadItem("synthetic-photo", "photo")
    private val state = DialogStore.State(PeerId(7), pendingAttach = listOf(photo), accessKnown = true)

    @Test
    fun attachmentOnlyAndPhotoOnlyPermissionsAreSupported() {
        assertTrue(mediaOptionsAllowed(state.copy(canSendPlain = false)))
        assertTrue(
            mediaOptionsAllowed(
                state.copy(
                    pendingAttach = listOf(
                        UploadItem(
                            "synthetic-file",
                            "document"
                        )
                    ), canSendPhotos = false
                )
            )
        )
        assertFalse(mediaOptionsAllowed(state.copy(canSendPhotos = false)))
    }

    @Test
    fun invalidAlbumsAndRestrictedComposerStatesAreRejected() {
        assertFalse(
            mediaOptionsAllowed(
                state.copy(
                    pendingAttach = listOf(
                        photo,
                        UploadItem("synthetic-file", "document")
                    )
                )
            )
        )
        assertFalse(mediaOptionsAllowed(state.copy(pendingAttach = List(11) { photo })))
        assertFalse(mediaOptionsAllowed(state.copy(pendingAttach = emptyList())))
        assertFalse(mediaOptionsAllowed(state.copy(sending = true)))
        assertFalse(mediaOptionsAllowed(state.copy(draftUnsupported = true)))
        assertFalse(mediaOptionsAllowed(state.copy(accessKnown = false)))
        assertFalse(mediaOptionsAllowed(state.copy(left = true)))
        assertFalse(mediaOptionsAllowed(state.copy(blockedByMe = true)))
        assertFalse(mediaOptionsAllowed(state.copy(canView = false)))
    }

    @Test
    fun newerAttachmentDraftReplyAndFormattingAreNeverConsumed() {
        assertTrue(
            mediaSelectionUnchanged(
                state,
                state.copy(draft = "new text", composerRevision = 1)
            )
        )
        assertFalse(mediaSelectionUnchanged(state, state.copy(attachmentRevision = 1)))
        assertTrue(mediaComposerUnchanged(state, state.copy(sending = true)))
        assertFalse(mediaComposerUnchanged(state, state.copy(composerRevision = 1)))
        assertFalse(mediaComposerUnchanged(state, state.copy(pendingAttach = emptyList())))
        assertFalse(mediaComposerUnchanged(state, state.copy(draft = "new text")))
        assertFalse(mediaComposerUnchanged(state, state.copy(draftReplyId = 42)))
        assertFalse(mediaComposerUnchanged(state, state.copy(draftFormatting = true)))
        assertFalse(mediaComposerUnchanged(state, state.copy(linkPreviewHidden = true)))
    }
}
