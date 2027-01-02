package id.vern.zetagram.feature.settings

/**
 * One searchable setting. [titleRes] and [subtitleRes] are the strings the row itself shows,
 * [pathRes] is the chain of page titles above it starting at Settings, and [page] is where a
 * tap lands. [keywords] are extra English aliases that are never displayed; the visible title,
 * subtitle, and path are matched in the current locale.
 */
internal data class SettingsSearchEntry(
    val titleRes: Int,
    val subtitleRes: Int? = null,
    val pathRes: List<Int>,
    val page: SettingsPage,
    val keywords: String = "",
)

internal data class ResolvedSettingsSearchEntry(
    val entry: SettingsSearchEntry,
    val title: String,
    val subtitle: String?,
    val path: List<String>,
)

/**
 * Every entry names a row or section that exists on [SettingsSearchEntry.page]. Rows that only
 * exist in some builds (debug surfaces) are included only when they are present.
 */
internal fun settingsSearchIndex(
    debugNotifications: Boolean,
    logsEnabled: Boolean,
    debugStatsEnabled: Boolean,
    // Server-reported Premium status; null = not loaded yet. Premium feature
    // entries hide only for a known free account, never on unknown.
    isPremium: Boolean? = null,
): List<SettingsSearchEntry> {
    val home = listOf(R.string.settings_title)
    val appearance = home + R.string.settings_storage_chats
    val appearanceMenu = home + R.string.settings_appearance
    val textTools = appearance + R.string.settings_text_tools
    val wallpaper = appearance + R.string.settings_wallpaper
    val premium = home + R.string.settings_premium
    val commerce = home + R.string.settings_commerce
    val archive = home + R.string.settings_archive
    val privacy = home + R.string.settings_privacy
    val notifications = home + R.string.settings_notifications
    val privateChats = notifications + R.string.settings_notifications_private
    val proxy = home + R.string.settings_proxy
    val devices = home + R.string.settings_devices
    val passkeys = devices + R.string.settings_passkeys
    val data = home + R.string.settings_data
    val autoDownloadWifi = data + R.string.settings_autodownload_wifi
    return buildList {
        add(
            SettingsSearchEntry(
                R.string.settings_add_account, null, home, SettingsPage.Home,
                "account add login sign in",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_logout, null, home, SettingsPage.Home,
                "log out sign out exit session",
            ),
        )

        if (isPremium != false) {
        add(
            SettingsSearchEntry(
                R.string.settings_premium, null, home, SettingsPage.Premium,
                "premium subscription account limits tier",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_premium_limits, null,
                premium, SettingsPage.Premium, "premium limits free account",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_premium_limit_file, null,
                premium, SettingsPage.Premium, "premium file upload size limit",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_premium_limit_message, null,
                premium, SettingsPage.Premium, "premium message length limit characters",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_premium_limit_caption, null,
                premium, SettingsPage.Premium, "premium caption length limit characters",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_premium_limit_bio, null,
                premium, SettingsPage.Premium, "premium bio length limit characters",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_premium_limit_pinned, null,
                premium, SettingsPage.Premium, "premium pinned chats limit",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_premium_limit_folders, null,
                premium, SettingsPage.Premium, "premium chat folders limit",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_premium_limit_folder_chats, null,
                premium, SettingsPage.Premium, "premium chats per folder limit",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_premium_limit_joined, null,
                premium, SettingsPage.Premium, "premium channels groups joined limit",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_premium_limit_gifs, null,
                premium, SettingsPage.Premium, "premium saved gifs limit",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_premium_limit_usernames, null,
                premium, SettingsPage.Premium, "premium public usernames limit",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_premium_all_limits, null,
                premium, SettingsPage.Premium, "premium all telegram limits",
            ),
        )
        }

        add(
            SettingsSearchEntry(
                R.string.settings_storage_chats, null,
                home, SettingsPage.Appearance, "look chats customize",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_appearance, null,
                home, SettingsPage.AppearanceMenu, "appearance theme accent blur color",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_blur, null,
                appearanceMenu, SettingsPage.AppearanceMenu, "blur frosted top bar",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_wallpaper, null,
                appearance, SettingsPage.Wallpaper, "wallpaper background chat image photo",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_message_text_size, null,
                appearance, SettingsPage.Appearance, "font text size typography",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_line_spacing, null,
                appearance, SettingsPage.Appearance, "font line spacing typography",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_letter_spacing, null,
                appearance, SettingsPage.Appearance, "font letter spacing typography",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_theme, null,
                appearanceMenu, SettingsPage.AppearanceMenu, "theme dark light system color mode night",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_dynamic_color, R.string.settings_dynamic_color_sub,
                appearanceMenu, SettingsPage.AppearanceMenu, "dynamic color material you wallpaper colors",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_accent, null,
                appearanceMenu, SettingsPage.AppearanceMenu, "accent color",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_chat_list, null,
                appearance, SettingsPage.Appearance, "chat list preview lines",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_preview_lines, null,
                appearance, SettingsPage.Appearance, "preview lines chat row",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_show_avatars, R.string.settings_show_avatars_sub,
                appearance, SettingsPage.Appearance, "avatar profile photo picture",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_avatar_profile_tap, R.string.settings_avatar_profile_tap_sub,
                appearance, SettingsPage.Appearance, "avatar tap profile",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_muted_counter, R.string.settings_muted_counter_sub,
                appearance, SettingsPage.Appearance, "muted counter badge unread",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_folders_at_bottom, R.string.settings_folders_at_bottom_sub,
                appearance, SettingsPage.Appearance, "folders bottom bar",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_show_stories, R.string.settings_show_stories_sub,
                appearance, SettingsPage.Appearance, "stories story row hide show",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_text_tools, null,
                appearance, SettingsPage.TextTools, "text tools translate ai writing",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_input_bar, null,
                appearance, SettingsPage.Appearance, "input bar composer message box keyboard",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_input_bar_left, R.string.settings_input_bar_left_sub,
                appearance, SettingsPage.Appearance, "composer left button emoji attach",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_input_bar_right, R.string.settings_input_bar_right_sub,
                appearance, SettingsPage.Appearance, "composer right button send attach",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_input_bar_send_by_enter,
                R.string.settings_input_bar_send_by_enter_sub,
                appearance, SettingsPage.Appearance, "enter send keyboard",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_input_bar_fix_previews,
                R.string.settings_input_bar_fix_previews_sub,
                appearance, SettingsPage.Appearance, "link preview fix",
            ),
        )

        add(
            SettingsSearchEntry(
                R.string.settings_chat_theme, R.string.settings_chat_theme_sub,
                appearanceMenu, SettingsPage.AppearanceMenu, "chat theme wallpaper per chat",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_night_schedule, null,
                appearanceMenu, SettingsPage.AppearanceMenu, "auto night mode dark schedule",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_language, null,
                appearance, SettingsPage.Appearance, "language locale translation interface",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_in_app_browser, null,
                appearance, SettingsPage.Appearance, "in-app browser open links inside",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_large_emoji, null,
                appearance, SettingsPage.Appearance, "large emoji big emoji",
            ),
        )

        add(
            SettingsSearchEntry(
                R.string.settings_text_tools_translation, null,
                textTools, SettingsPage.TextTools, "translate translation language",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_text_tools_manual_enabled, null,
                textTools, SettingsPage.TextTools, "translate message menu",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_text_tools_chat_enabled, null,
                textTools, SettingsPage.TextTools, "translate chat bar",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_text_tools_excluded, null,
                textTools, SettingsPage.TextTools, "language exclude translate",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_input_bar_ai_button, R.string.settings_input_bar_ai_button_sub,
                textTools, SettingsPage.TextTools, "ai writing write button",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_text_tools_provider, null,
                textTools, SettingsPage.TextTools, "ai provider openai api model",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_text_tools_base_url, null,
                textTools, SettingsPage.TextTools, "ai provider base url endpoint",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_text_tools_model, null,
                textTools, SettingsPage.TextTools, "ai model provider",
            ),
        )

        add(
            SettingsSearchEntry(
                R.string.settings_wallpaper_device, null,
                wallpaper, SettingsPage.Wallpaper, "wallpaper photo gallery device image",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_wallpaper_telegram, null,
                wallpaper, SettingsPage.Wallpaper, "wallpaper telegram catalog",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_wallpaper_none, null,
                wallpaper, SettingsPage.Wallpaper, "no wallpaper remove background",
            ),
        )

        add(
            SettingsSearchEntry(
                R.string.settings_folders, R.string.settings_folders_sub,
                home, SettingsPage.Folders, "folders organize chats",
            ),
        )

        add(
            SettingsSearchEntry(
                R.string.settings_archive, R.string.settings_archive_sub,
                home, SettingsPage.Archive,
                "archive archived chats keep unmuted auto-archive hide",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_stickers_gifs, R.string.settings_stickers_gifs_sub,
                home, SettingsPage.StickersGifs,
                "stickers emoji gifs saved trending archived favorite packs",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_archive_keep_unmuted,
                R.string.settings_archive_keep_unmuted_sub,
                archive, SettingsPage.Archive,
                "archive keep archived unmuted new messages",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_archive_keep_folders,
                R.string.settings_archive_keep_folders_sub,
                archive, SettingsPage.Archive,
                "archive keep archived chats from folders new messages",
            ),
        )
        if (isPremium != false) {
            add(
                SettingsSearchEntry(
                    R.string.settings_archive_autoarchive, null,
                    archive, SettingsPage.Archive,
                    "archive mute new non-contacts premium autoarchive",
                ),
            )
        }
        add(
            SettingsSearchEntry(
                R.string.settings_archive_hide, R.string.settings_archive_hide_sub,
                archive, SettingsPage.Archive, "hide archive archived chats list",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_archive_no_unarchive_swipe,
                R.string.settings_archive_no_unarchive_swipe_sub,
                archive, SettingsPage.Archive, "unarchive swipe archived chat",
            ),
        )

        add(
            SettingsSearchEntry(
                R.string.settings_commerce, R.string.settings_commerce_sub,
                home, SettingsPage.Commerce,
                "commerce stars gifts business premium bots invoices payments ton",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_commerce_stars, null,
                commerce, SettingsPage.Commerce, "stars ton balance transactions subscriptions",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_commerce_gifts, null,
                commerce, SettingsPage.Commerce, "star gifts collectible upgrade transfer convert",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_commerce_invoice, null,
                commerce, SettingsPage.Commerce, "invoice payment form receipt shipping checkout",
            ),
        )
        if (isPremium != false) add(
            SettingsSearchEntry(
                R.string.settings_commerce_business, null,
                commerce, SettingsPage.Commerce,
                "telegram business greeting away opening hours location chatbot quick replies intro",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_commerce_paid, null,
                commerce, SettingsPage.Commerce, "paid media paid reaction stars unlock",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_commerce_bot, null,
                commerce, SettingsPage.Commerce, "bot webapp mini app game login url auth",
            ),
        )

        add(
            SettingsSearchEntry(
                R.string.settings_privacy, R.string.settings_privacy_page_sub,
                home, SettingsPage.Privacy,
                "privacy blocked users block unblock default reaction quick reaction",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_privacy_blocked_users, null,
                privacy, SettingsPage.Privacy, "blocked users unblock block list",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_privacy_default_reaction,
                R.string.settings_privacy_default_reaction_sub,
                privacy, SettingsPage.Privacy, "default reaction quick reaction double tap emoji",
            ),
        )

        add(
            SettingsSearchEntry(
                R.string.settings_notifications, R.string.settings_notifications_sub,
                home, SettingsPage.Notifications, "notifications sounds alerts mute",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_provider, null,
                notifications, SettingsPage.Notifications,
                "push provider fcm unifiedpush delivery",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_distributor, null,
                notifications, SettingsPage.Notifications,
                "unifiedpush distributor push service",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_gateway, R.string.settings_notifications_gateway_sub,
                notifications, SettingsPage.Notifications,
                "custom server gateway push",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_bubbles, R.string.settings_notifications_bubbles_sub,
                notifications, SettingsPage.Notifications, "bubbles floating window",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_nomuted, R.string.settings_notifications_nomuted_sub,
                notifications, SettingsPage.Notifications, "battery background muted save",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_private,
                R.string.settings_notifications_category_sub,
                notifications, SettingsPage.NotificationCategory("users"),
                "private chats mute sound preview",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_groups,
                R.string.settings_notifications_category_sub,
                notifications, SettingsPage.NotificationCategory("chats"),
                "groups mute sound preview",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_channels,
                R.string.settings_notifications_category_sub,
                notifications, SettingsPage.NotificationCategory("broadcasts"),
                "channels mute sound preview",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_preview, null,
                privateChats, SettingsPage.NotificationCategory("users"),
                "message preview notification",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_sound, null,
                privateChats, SettingsPage.NotificationCategory("users"),
                "notification sound tone",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_vibrate, null,
                privateChats, SettingsPage.NotificationCategory("users"),
                "vibrate vibration notification",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_led, null,
                privateChats, SettingsPage.NotificationCategory("users"),
                "led light notification",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_priority, null,
                privateChats, SettingsPage.NotificationCategory("users"),
                "priority heads up notification",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_popup, null,
                privateChats, SettingsPage.NotificationCategory("users"),
                "popup notification",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_exceptions,
                R.string.settings_notifications_exceptions_sub,
                notifications, SettingsPage.NotificationExceptions,
                "exceptions custom mute per chat",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_folders, null,
                notifications, SettingsPage.Notifications, "folder mute notifications",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_calls_vibrate, null,
                notifications, SettingsPage.Notifications, "calls vibrate vibration",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_calls_ringtone, null,
                notifications, SettingsPage.Notifications, "calls ringtone sound",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_inapp_sound, null,
                notifications, SettingsPage.Notifications, "in-app sounds",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_inapp_vibrate, null,
                notifications, SettingsPage.Notifications, "in-app vibrate vibration",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_inapp_preview, null,
                notifications, SettingsPage.Notifications, "in-app preview banner",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_inchat_sound, null,
                notifications, SettingsPage.Notifications, "in-chat sounds",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_inapp_priority, null,
                notifications, SettingsPage.Notifications, "heads up popup priority",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_contact_joined, null,
                notifications, SettingsPage.Notifications, "contact joined telegram",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_pinned, null,
                notifications, SettingsPage.Notifications, "pinned messages notification",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_badge_show, null,
                notifications, SettingsPage.Notifications, "badge unread counter icon",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_badge_muted, null,
                notifications, SettingsPage.Notifications, "badge muted chats counter",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_badge_messages, null,
                notifications, SettingsPage.Notifications, "badge count unread messages",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_repeat, null,
                notifications, SettingsPage.Notifications, "repeat reminder notifications",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_system_notifications, null,
                notifications, SettingsPage.Notifications, "android system notification channel",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_notifications_reset, R.string.settings_notifications_reset_sub,
                notifications, SettingsPage.Notifications, "reset defaults notifications",
            ),
        )
        if (debugNotifications) {
            add(
                SettingsSearchEntry(
                    R.string.settings_notifications_debug,
                    null,
                    notifications, SettingsPage.NotificationDebug, "debug token test push",
                ),
            )
        }

        add(
            SettingsSearchEntry(
                R.string.settings_proxy, R.string.settings_proxy_sub,
                home, SettingsPage.Proxy, "proxy socks5 mtproto connection server",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_proxy_add, null,
                proxy, SettingsPage.Proxy, "add proxy server",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_proxy_saved_list, null,
                proxy, SettingsPage.Proxy, "saved proxies list",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_proxy_transport, null,
                proxy, SettingsPage.Proxy, "transport padded http proxy",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_proxy_disable, null,
                proxy, SettingsPage.Proxy, "disable proxy direct connection",
            ),
        )

        add(
            SettingsSearchEntry(
                R.string.settings_devices, R.string.settings_devices_sub,
                home, SettingsPage.Devices, "devices sessions linked desktop security",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_devices_link, R.string.settings_devices_scan_hint,
                devices, SettingsPage.Devices, "link desktop qr scan login",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_passkeys, R.string.settings_passkeys_hint,
                devices, SettingsPage.Passkeys,
                "passkey biometric fingerprint face pin security lock login credential",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_passkeys_create, null,
                passkeys, SettingsPage.Passkeys, "create passkey fingerprint biometric",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_devices_terminate, null,
                devices, SettingsPage.Devices, "terminate session sign out device",
            ),
        )

        add(
            SettingsSearchEntry(
                R.string.settings_data, R.string.settings_data_sub,
                home, SettingsPage.Data, "data storage cache download backup cloud",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_cache, R.string.settings_cache_sub,
                data, SettingsPage.Data, "cache storage media disk backup cloud",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_cache_limit, null,
                data, SettingsPage.Data, "cache size limit maximum storage",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_clear_cache, null,
                data, SettingsPage.Data, "clear cache free storage delete",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_storage_chats, null,
                data, SettingsPage.Data, "chat storage per chat clear downloaded",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_autodownload, null,
                data, SettingsPage.Data, "auto download media automatic",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_autodownload_wifi, null,
                data, SettingsPage.AutoDownload("wifi"), "wifi download media",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_autodownload_mobile, null,
                data, SettingsPage.AutoDownload("mobile"), "mobile data download media",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_autodownload_roaming, null,
                data, SettingsPage.AutoDownload("roaming"), "roaming download media",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_autodownload_enable, R.string.settings_autodownload_enable_sub,
                autoDownloadWifi, SettingsPage.AutoDownload("wifi"), "auto download enable wifi",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_autodownload_photos, null,
                autoDownloadWifi, SettingsPage.AutoDownload("wifi"), "download photos wifi",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_autodownload_videos, null,
                autoDownloadWifi, SettingsPage.AutoDownload("wifi"), "download videos wifi",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_autodownload_gifs, null,
                autoDownloadWifi, SettingsPage.AutoDownload("wifi"), "download gifs wifi",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_autodownload_files, null,
                autoDownloadWifi, SettingsPage.AutoDownload("wifi"), "download files wifi",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_autodownload_preload_video,
                R.string.settings_autodownload_preload_video_sub,
                autoDownloadWifi, SettingsPage.AutoDownload("wifi"), "preload stream large videos",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_autodownload_reset, R.string.settings_autodownload_reset_sub,
                data, SettingsPage.Data, "reset auto download defaults",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_autoplay_gifs, null,
                data, SettingsPage.Data, "autoplay gifs animation",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_autoplay_videos, R.string.settings_autoplay_videos_sub,
                data, SettingsPage.Data, "autoplay videos playback",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_save_to_gallery, null,
                data, SettingsPage.Data, "save to gallery photos media download",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_download_folder, null,
                data, SettingsPage.Data, "download folder directory save files",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_keep_media, null,
                data, SettingsPage.Data, "keep media cache retention forever",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_call_data_usage, null,
                data, SettingsPage.Data, "less data for calls call data usage",
            ),
        )
        add(
            SettingsSearchEntry(
                R.string.settings_streaming, null,
                data, SettingsPage.Data, "streaming stream videos playback",
            ),
        )
        if (logsEnabled) {
            add(
                SettingsSearchEntry(
                    R.string.settings_logs, null,
                    data, SettingsPage.Logs, "logs debug events",
                ),
            )
        }
        if (debugStatsEnabled) {
            add(
                SettingsSearchEntry(
                    R.string.settings_debug_stats, null,
                    data, SettingsPage.DebugStats, "debug stats rpc timings",
                ),
            )
        }
    }
}

/**
 * Every whitespace-separated token of [query] must appear in the entry title, subtitle, path,
 * or keywords. Title matches rank above subtitle, path, and keyword matches; index order breaks
 * ties. A blank query matches nothing: the search screen shows its hint instead.
 */
internal fun filterSettingsSearch(
    entries: List<ResolvedSettingsSearchEntry>,
    query: String,
): List<ResolvedSettingsSearchEntry> {
    val tokens = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return emptyList()
    return entries.mapIndexedNotNull { index, resolved ->
        val title = resolved.title.lowercase()
        val haystack = buildString {
            append(title)
            resolved.subtitle?.let { append(' ').append(it.lowercase()) }
            resolved.path.forEach { append(' ').append(it.lowercase()) }
            append(' ').append(resolved.entry.keywords)
        }
        if (!tokens.all { it in haystack }) return@mapIndexedNotNull null
        val rank = when {
            tokens.all { title.startsWith(it) } -> 0
            tokens.all { it in title } -> 1
            else -> 2
        }
        Triple(rank, index, resolved)
    }.sortedWith(compareBy({ it.first }, { it.second })).map { it.third }
}
