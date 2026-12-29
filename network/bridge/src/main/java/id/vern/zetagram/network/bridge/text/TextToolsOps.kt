package id.vern.zetagram.network.bridge.text

import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.AiTextResult
import id.vern.zetagram.core.models.AiTextTone
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.TextToolText
import id.vern.zetagram.core.models.TextToolsAvailability

interface TextToolsOps {
    suspend fun getTextToolsAvailability(chatId: PeerId): Outcome<TextToolsAvailability> =
        Outcome.Err("Text tools unavailable")

    suspend fun translateMessageTexts(
        chatId: PeerId,
        messageIds: List<Int>,
        toLang: String,
    ): Outcome<List<TextToolText>> = Outcome.Err("Message translation unavailable")

    suspend fun translateTexts(
        texts: List<TextToolText>,
        toLang: String,
    ): Outcome<List<TextToolText>> = Outcome.Err("Text translation unavailable")

    suspend fun summarizeText(
        text: TextToolText,
        toLang: String? = null,
        tone: String? = null,
    ): Outcome<TextToolText> = Outcome.Err("Summaries unavailable")

    suspend fun summarizeMessageText(
        chatId: PeerId,
        messageId: Int,
        toLang: String? = null,
        tone: String? = null,
    ): Outcome<TextToolText> = Outcome.Err("Summaries unavailable")

    suspend fun composeTextWithAi(
        text: TextToolText,
        proofread: Boolean = false,
        emojify: Boolean = false,
        toLang: String? = null,
        tone: String? = null,
    ): Outcome<AiTextResult> = Outcome.Err("AI composition unavailable")

    suspend fun getAiTextTones(): Outcome<List<AiTextTone>> = Outcome.Err("AI tones unavailable")

    suspend fun togglePeerTextTranslations(
        chatId: PeerId,
        disabled: Boolean,
    ): Outcome<Unit> = Outcome.Err("Translation preferences unavailable")

    suspend fun createAiTextTone(
        title: String,
        prompt: String,
        emojiId: Long,
        displayAuthor: Boolean,
    ): Outcome<AiTextTone> = Outcome.Err("AI tone creation unavailable")

    suspend fun updateAiTextTone(
        key: String,
        title: String,
        prompt: String,
        emojiId: Long,
        displayAuthor: Boolean,
    ): Outcome<AiTextTone> = Outcome.Err("AI tone editing unavailable")

    suspend fun saveAiTextTone(
        key: String,
        unsave: Boolean,
    ): Outcome<Unit> = Outcome.Err("AI tone saving unavailable")

    suspend fun deleteAiTextTone(key: String): Outcome<Unit> =
        Outcome.Err("AI tone deletion unavailable")

    suspend fun getAiTextTone(key: String): Outcome<AiTextTone> =
        Outcome.Err("AI tone lookup unavailable")

    suspend fun getAiTextToneExample(key: String): Outcome<TextToolText> =
        Outcome.Err("AI tone examples unavailable")
}
