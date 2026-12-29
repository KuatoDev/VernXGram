package id.vern.zetagram.feature.chats

import id.vern.zetagram.core.models.Message

/** History arrives newest first; the preview sheet reads oldest to newest like the dialog. */
fun previewMessages(messages: List<Message>): List<Message> =
    messages
        .distinctBy { it.id }
        .sortedWith(compareBy<Message> { it.date }.thenBy { it.id.id })

/**
 * Body line for one previewed message: its real text when it has one, otherwise the media
 * label (with the file name for documents), otherwise [fallbackLabel].
 */
fun chatPreviewBody(
    message: Message,
    mediaLabel: (String) -> String?,
    fallbackLabel: String,
): String {
    val text = message.text?.trim().orEmpty()
    val label = message.mediaKind?.let(mediaLabel)
    return when {
        text.isNotEmpty() && label != null -> "$label, $text"
        text.isNotEmpty() -> text
        label != null && !message.fileName.isNullOrBlank() -> "$label, ${message.fileName}"
        label != null -> label
        !message.fileName.isNullOrBlank() -> message.fileName.orEmpty()
        else -> fallbackLabel
    }
}
