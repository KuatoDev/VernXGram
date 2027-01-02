package id.vern.zetagram.feature.settings

import kotlinx.serialization.Serializable

@Serializable
sealed interface SettingsPage {
    @Serializable
    data object Home : SettingsPage

    @Serializable
    data object Search : SettingsPage

    @Serializable
    data object Passkeys : SettingsPage

    @Serializable
    data object Devices : SettingsPage

    @Serializable
    data object Contacts : SettingsPage

    @Serializable
    data object DeviceScanner : SettingsPage

    @Serializable
    data object Proxy : SettingsPage

    @Serializable
    data object Data : SettingsPage

    /** Auto-download rules for `wifi`, `mobile`, or `roaming`. */
    @Serializable
    data class AutoDownload(
        val network: String,
    ) : SettingsPage

    @Serializable
    data object TextTools : SettingsPage

    @Serializable
    data object Premium : SettingsPage

    @Serializable
    data object Commerce : SettingsPage

    @Serializable
    data object Appearance : SettingsPage

    @Serializable
    data object AppearanceMenu : SettingsPage

    @Serializable
    data object Wallpaper : SettingsPage

    @Serializable
    data object Folders : SettingsPage

    @Serializable
    data object Archive : SettingsPage

    @Serializable
    data object Privacy : SettingsPage

    @Serializable
    data object StickersGifs : SettingsPage

    @Serializable
    data object Account : SettingsPage

    @Serializable
    data object Notifications : SettingsPage

    /** Notification rules for one peer kind: `users`, `chats` or `broadcasts`. */
    @Serializable
    data class NotificationCategory(
        val kind: String,
    ) : SettingsPage

    @Serializable
    data object NotificationExceptions : SettingsPage

    @Serializable
    data object NotificationDebug : SettingsPage

    @Serializable
    data object DebugStats : SettingsPage

    @Serializable
    data object Logs : SettingsPage
}
