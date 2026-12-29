package id.vern.zetagram.core.models

/** One server row for commerce lists (gift, transaction, option, ...). */
data class CommerceRow(
    val id: String,
    val title: String,
    val subtitle: String,
    val amount: Long,
    val extra: String,
    /** Gift sticker document id from the server (`starGift.sticker`); 0 when none. */
    val stickerDocumentId: Long = 0L,
)

data class StarsStatus(
    val balance: Long,
    val nanos: Int,
    val ton: Boolean,
    val nextOffset: String?,
    val rows: List<CommerceRow>,
)

data class PaymentForm(
    val formId: Long,
    val kind: String,
    val title: String,
    val description: String,
    val currency: String,
    val total: Long,
    val url: String,
    val nativeProvider: String?,
    val canSaveCredentials: Boolean,
    val passwordMissing: Boolean,
    val savedCredentials: List<CommerceRow>,
    val prices: List<CommerceRow>,
    val needsName: Boolean,
    val needsPhone: Boolean,
    val needsEmail: Boolean,
    val needsShipping: Boolean,
    val flexible: Boolean,
)

data class ValidatedPaymentInfo(
    val id: String?,
    val shippingOptions: List<CommerceRow>,
)

data class PaymentResult(
    val kind: String,
    val url: String?,
)

data class BotWebView(
    val url: String,
    val queryId: Long?,
    val fullsize: Boolean,
)
