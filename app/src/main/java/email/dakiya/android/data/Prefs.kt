package email.dakiya.android.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import email.dakiya.android.i18n.t
import email.dakiya.android.api.SenderLogo
import email.dakiya.android.api.SenderPictures
import email.dakiya.android.ui.calendar.CalendarView

/** What a swipe on a row does. */
enum class SwipeAction {
    Archive, Delete, ReplyLater, Nothing;

    val label: String
        get() = when (this) {
            Archive -> t("Archive")
            Delete -> t("Delete")
            ReplyLater -> t("Reply later")
            Nothing -> t("Nothing")
        }
}

/**
 * The picture shown for a sender: their photo in contacts and their brand's logo (BIMI), in the order chosen on the
 * web, the logo only while brand logos are on there. Null leaves their initials.
 */
/**
 * Every picture of a sender, in the order chosen on the web, to try in turn: the contact photo and the logos, Brandfetch's
 * among them (missing ones give way to the next).
 */
fun senderPictures(choice: SenderPictures, photo: String?, logo: String?, logos: List<SenderLogo> = emptyList()): List<String> {
    if (choice.sources.isEmpty()) return listOfNotNull(senderPicture(choice, photo, logo, logos))
    return choice.sources.filter { it.on }.flatMap { source -> if (source.id == "contact") listOfNotNull(photo) else logos.filter { it.source == source.id }.map { it.url } }.distinct()
}

/** The first picture of a sender, for where only one can be shown (the message page): Brandfetch's passed over. */
fun senderPicture(choice: SenderPictures, photo: String?, logo: String?, logos: List<SenderLogo> = emptyList()): String? {
    // The order chosen on the web: the first source on that has a picture. Brandfetch's logos load from Brandfetch
    // and may be missing, which the phone cannot fall back from, so it is passed over here.
    if (choice.sources.isNotEmpty()) {
        for (source in choice.sources) {
            if (!source.on) continue
            val found = if (source.id == "contact") photo else if (source.id == "brandfetch") null else logos.firstOrNull { it.source == source.id }?.url
            if (found != null) return found
        }
        return null
    }
    val brand = if (choice.brandLogos) logo else null
    return if (choice.order == "logo") brand ?: photo else photo ?: brand
}

enum class ThemeChoice {
    System, Light, Dark;

    val label: String
        get() = when (this) {
            System -> t("Same as the phone")
            Light -> t("Light")
            Dark -> t("Dark")
        }
}

/** The app's own settings, kept on this phone; the web's settings stay on the web. */
data class AppPrefs(
    val theme: ThemeChoice = ThemeChoice.System,
    /** Pictures from senders' servers shown without asking (still through Dakiya's proxy). */
    val alwaysShowPictures: Boolean = false,
    val swipeRight: SwipeAction = SwipeAction.Archive,
    val swipeLeft: SwipeAction = SwipeAction.Delete,
    /** Calendars left out of the calendar, by id. */
    val hiddenCalendars: Set<String> = emptySet(),
    /** The calendar's view last chosen; the agenda until one is. */
    val calendarView: CalendarView = CalendarView.Agenda,
    /** Android 13's question whether the app may show notifications has been asked; after that it is in Android's settings. */
    val askedNotifications: Boolean = false,
    /** How many days of every inbox are kept on the phone for reading offline; 0 keeps none. */
    val offlineDays: Int = 30,
    /** The most the mail kept offline may take, in megabytes. */
    val offlineMb: Int = 250,
    /** Whether mail is fetched ahead for offline on mobile data too, not only on Wi-Fi. */
    val offlineOnMobile: Boolean = false,
    /** Whether attachments (up to [OFFLINE_ATTACHMENT_MB] each) are kept as well. */
    val offlineAttachments: Boolean = false,
    /** With all accounts in the menu, the accounts whose folders are open; all start shut. */
    val openAccounts: Set<String> = emptySet(),
    /** A fingerprint (or the phone's screen lock) is asked for to open Dakiya. */
    val appLock: Boolean = false,
    /** The inbox in sections (Primary, Newsletters, Receipts, Notifications). */
    val inboxSections: Boolean = false,
    /** The list broken up under Today, Yesterday and earlier days, as the web's; on unless turned off. */
    val dateHeadings: Boolean = true,
    /** Folders pinned at the top of the menu, by id, in the order they were pinned; kept on this phone, as the web keeps its own. */
    val favouriteFolders: List<String> = emptyList(),
    /** The searches made lately, newest first; kept on this phone only. */
    val recentSearches: List<String> = emptyList(),
    /** Mail from people never heard from before waits under Screener until let in or blocked, as on the web. */
    val screener: Boolean = false,
)

/** The largest attachment kept for reading offline. */
const val OFFLINE_ATTACHMENT_MB = 5

/** The choices offered for reading offline. */
val OFFLINE_DAY_CHOICES = listOf(0, 7, 30, 90)
val OFFLINE_MB_CHOICES = listOf(100, 250, 500, 1000)

class Prefs(context: Context) {
    private val store = context.getSharedPreferences("dakiya-settings", Context.MODE_PRIVATE)
    private val _value = MutableStateFlow(read())
    val value: StateFlow<AppPrefs> = _value.asStateFlow()

    private fun read() = AppPrefs(
        theme = runCatching { ThemeChoice.valueOf(store.getString("theme", null) ?: "") }.getOrDefault(ThemeChoice.System),
        alwaysShowPictures = store.getBoolean("alwaysShowPictures", false),
        swipeRight = runCatching { SwipeAction.valueOf(store.getString("swipeRight", null) ?: "") }.getOrDefault(SwipeAction.Archive),
        swipeLeft = runCatching { SwipeAction.valueOf(store.getString("swipeLeft", null) ?: "") }.getOrDefault(SwipeAction.Delete),
        hiddenCalendars = store.getStringSet("hiddenCalendars", emptySet())?.toSet() ?: emptySet(),
        calendarView = runCatching { CalendarView.valueOf(store.getString("calendarView", null) ?: "") }.getOrDefault(CalendarView.Agenda),
        askedNotifications = store.getBoolean("askedNotifications", false),
        offlineDays = store.getInt("offlineDays", 30).takeIf { it in OFFLINE_DAY_CHOICES } ?: 30,
        offlineMb = store.getInt("offlineMb", 250).takeIf { it in OFFLINE_MB_CHOICES } ?: 250,
        offlineOnMobile = store.getBoolean("offlineOnMobile", false),
        offlineAttachments = store.getBoolean("offlineAttachments", false),
        appLock = store.getBoolean("appLock", false),
        inboxSections = store.getBoolean("inboxSections", false),
        dateHeadings = store.getBoolean("dateHeadings", true),
        openAccounts = store.getStringSet("openAccounts", emptySet())?.toSet() ?: emptySet(),
        screener = store.getBoolean("screener", false),
        favouriteFolders = store.getString("favouriteFolders", null)?.split('\n')?.filter { it.isNotBlank() } ?: emptyList(),
        recentSearches = store.getString("recentSearches", null)?.split('\n')?.filter { it.isNotBlank() } ?: emptyList(),
    )

    fun update(change: (AppPrefs) -> AppPrefs) {
        val next = change(_value.value)
        store.edit()
            .putString("theme", next.theme.name)
            .putBoolean("alwaysShowPictures", next.alwaysShowPictures)
            .putString("swipeRight", next.swipeRight.name)
            .putString("swipeLeft", next.swipeLeft.name)
            .putStringSet("hiddenCalendars", next.hiddenCalendars)
            .putString("calendarView", next.calendarView.name)
            .putBoolean("askedNotifications", next.askedNotifications)
            .putInt("offlineDays", next.offlineDays)
            .putInt("offlineMb", next.offlineMb)
            .putBoolean("offlineOnMobile", next.offlineOnMobile)
            .putBoolean("offlineAttachments", next.offlineAttachments)
            .putBoolean("appLock", next.appLock)
            .putBoolean("inboxSections", next.inboxSections)
            .putBoolean("dateHeadings", next.dateHeadings)
            .putStringSet("openAccounts", next.openAccounts)
            .putBoolean("screener", next.screener)
            .putString("favouriteFolders", next.favouriteFolders.joinToString("\n"))
            .putString("recentSearches", next.recentSearches.joinToString("\n"))
            .apply()
        _value.value = next
    }
}
