package id.vern.zetagram.core.models

/** Current account capabilities shared by the application components. */
class AccountState {
    /** Server-reported Premium status; null = not known yet, never treated as free. */
    @Volatile
    var isPremium: Boolean? = null
}
