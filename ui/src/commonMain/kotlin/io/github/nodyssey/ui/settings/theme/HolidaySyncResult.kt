package io.github.nodyssey.ui.settings.theme
import io.github.nodyssey.data.account.AccountSettingsRepository
import io.github.nodyssey.data.settings.SettingsRepository
import io.github.nodyssey.ui.account.AccountMessage
import io.github.nodyssey.ui.account.toAccountMessage
import kotlinx.coroutines.CancellationException
internal sealed interface HolidaySyncResult {
    data object Synced : HolidaySyncResult
    data object Superseded : HolidaySyncResult
    data class Failed(val message: AccountMessage) : HolidaySyncResult
}

/** Shared local-mirror/remote-account write path for the theme gallery and home header. */
internal suspend fun saveHolidayThemePreference(
    enabled: Boolean,
    signedIn: Boolean,
    settings: SettingsRepository,
    account: AccountSettingsRepository?,
    accountFingerprint: Int? = null,
): HolidaySyncResult {
    // Match the existing account preference screen: update the device immediately, then push the
    // same account preference through the already-configured account repository when signed in.
    settings.setHolidayTheme(enabled)
    if (!signedIn || account == null) return HolidaySyncResult.Synced
    return try {
        account.setHolidayTheme(enabled)
        HolidaySyncResult.Synced
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Throwable) {
        HolidaySyncResult.Failed(failure.toAccountMessage())
    }
}
