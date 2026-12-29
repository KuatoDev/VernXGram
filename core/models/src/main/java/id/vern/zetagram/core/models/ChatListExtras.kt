package id.vern.zetagram.core.models

data class SavedTag(
    val emoticon: String,
    val documentId: Long = 0L,
    val title: String = "",
    val count: Int = 0,
)

data class FolderTags(
    val tagsEnabled: Boolean,
    val colors: Map<Int, Int?>,
)

data class SuggestedFolder(
    val title: String,
    val description: String,
)

enum class ReportReasonKind(val wire: String) {
    Spam("spam"),
    Violence("violence"),
    Pornography("pornography"),
    ChildAbuse("child_abuse"),
    Copyright("copyright"),
    Fake("fake"),
    IllegalDrugs("illegal_drugs"),
    PersonalDetails("personal_details"),
    GeoIrrelevant("geo_irrelevant"),
    Other("other"),
}

sealed interface ReportFlow {
    data class ChooseOption(
        val title: String,
        val options: List<Option>,
    ) : ReportFlow {
        data class Option(val text: String, val option: ByteArray) {
            override fun equals(other: Any?): Boolean =
                other is Option && text == other.text && option.contentEquals(other.option)

            override fun hashCode(): Int = 31 * text.hashCode() + option.contentHashCode()
        }
    }

    data class AddComment(
        val option: ByteArray,
        val optional: Boolean,
    ) : ReportFlow {
        override fun equals(other: Any?): Boolean =
            other is AddComment && optional == other.optional &&
                option.contentEquals(other.option)

        override fun hashCode(): Int = 31 * option.contentHashCode() + optional.hashCode()
    }

    data object Reported : ReportFlow
}

data class SavedTagMessage(
    val id: Int,
    val text: String,
    val date: Int,
)
