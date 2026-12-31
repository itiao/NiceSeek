package io.github.nodyssey.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.preferencesDataStoreFile
import io.github.nodyssey.data.imagehost.ImageHostSecretEncryptionMigration
import io.github.nodyssey.data.imagehost.LEGACY_NODE_IMAGE_KEY
import io.github.nodyssey.data.imagehost.LegacyNodeImageCleanupMigration
import io.github.nodyssey.data.imagehost.LegacyNodeImageKeyMigration
import io.github.nodyssey.platform.KeystoreSecretCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Every `DataStore` file the app owns, and the only place a `Context` is needed to open one.
 *
 * They are gathered here rather than sitting beside the repositories that read them because opening
 * a file is the one part of storing a setting that is about Android: `preferencesDataStore` is a
 * `Context` extension, it decides where on the filesystem the file goes, and it enforces one
 * instance per name per process. What is *in* the file — the keys, the defaults, the migrations —
 * is a fact about the app, and that stayed with the repository.
 *
 * The names are load-bearing. Each one is an existing file on every installed device; renaming one
 * is indistinguishable, from the app's side, from the user never having opened the screen.
 */
internal val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
)

internal val Context.accountsDataStore: DataStore<Preferences> by preferencesDataStore(name = "accounts")

internal val Context.proxyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "proxy",
)

/**
 * 加密 DNS's own file rather than a corner of the proxy's.
 *
 * They are two settings that happen to sit in the same section of 设置: one decides where a request
 * goes, the other how a name becomes an address, and either is useful with the other switched off.
 */
internal val Context.dnsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "dns",
)

/*
 * Android's composer stores are fixed to NodeSeek. Their historical file names are intentional:
 * keeping them lets existing installations continue to see their saved drafts after the UI cleanup.
 */
private val Context.nodeSeekPostComposerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "post-composer",
)

private val Context.nodeSeekCommentComposerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "comment-composer",
)

internal fun Context.postComposerDataStore(): DataStore<Preferences> = nodeSeekPostComposerDataStore

internal fun Context.commentComposerDataStore(): DataStore<Preferences> = nodeSeekCommentComposerDataStore

internal val Context.vpsCalculatorDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "vps-calculator",
)

internal val Context.offlineDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "offline",
)

private const val LEGACY_NODE_IMAGE_STORE_NAME = "nodeimage"

internal val Context.imageHostDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "imagehost",
    produceMigrations = { context ->
        val appContext = context.applicationContext
        listOf(
            LegacyNodeImageKeyMigration(
                readLegacyKey = { appContext.readLegacyNodeImageKey() },
            ),
            // After the one above, not before: the key it copies in arrives in plaintext, and this is
            // what turns it into ciphertext on the same first read.
            ImageHostSecretEncryptionMigration(KeystoreSecretCipher()),
            // After encryption, not before: deletes the legacy plaintext file once the new store is
            // initialized and holds no unencrypted NodeImage token, and cleans up leftovers from
            // installs that migrated on an earlier version.
            LegacyNodeImageCleanupMigration(
                hasLegacyStore = { appContext.hasLegacyNodeImageStore() },
                clearLegacyStore = { appContext.clearLegacyNodeImageStore() },
            ),
        )
    },
)

internal val Context.mailDataStore: DataStore<Preferences> by preferencesDataStore(name = "seek-mail")

/**
 * Where the NodeImage key lived when nodeimage.com was the only host the app could talk to.
 *
 * Kept declared only so [LegacyNodeImageKeyMigration] can read it once before
 * [LegacyNodeImageCleanupMigration] deletes the file once the encrypted credential is persisted.
 */
private val Context.legacyNodeImageDataStore: DataStore<Preferences> by preferencesDataStore(
    name = LEGACY_NODE_IMAGE_STORE_NAME,
)

private suspend fun Context.hasLegacyNodeImageStore(): Boolean = withContext(Dispatchers.IO) {
    preferencesDataStoreFile(LEGACY_NODE_IMAGE_STORE_NAME).exists()
}

private suspend fun Context.readLegacyNodeImageKey(): String? {
    if (!hasLegacyNodeImageStore()) return null
    return legacyNodeImageDataStore.data.first()[LEGACY_NODE_IMAGE_KEY]
}

internal suspend fun Context.clearLegacyNodeImageStore() = withContext(Dispatchers.IO) {
    val file = preferencesDataStoreFile(LEGACY_NODE_IMAGE_STORE_NAME)
    if (!file.exists()) return@withContext
    if (file.delete() || !file.exists()) return@withContext
    // Deleting the file failed while it still exists on disk; fall back to removing the key entry.
    try {
        legacyNodeImageDataStore.edit { it.remove(LEGACY_NODE_IMAGE_KEY) }
    } catch (_: IOException) {
        // Corrupt or unreadable file that could not be unlinked; backup rules still exclude it.
    }
}

/** Monitor panel configuration and snapshots. */
internal val Context.serverProbeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "server-probes",
)

/** Authenticated panel credentials and private snapshots; values are encrypted with SecretCipher. */
internal val Context.probeCredentialsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "server-probe-credentials",
)
