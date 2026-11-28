package io.github.nodyssey.di

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import io.github.nodyssey.core.Site
import io.github.nodyssey.data.ReadingHistoryAccounts
import io.github.nodyssey.data.local.ReadMarkEntity
import io.github.nodyssey.data.local.ReadingPositionEntity
import io.github.nodyssey.data.local.UserNoteEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SiteStorageRetentionTest {
    @Test
    fun `NodeSeek draft stores keep the existing files and reuse their instances`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val draftKey = stringPreferencesKey("draft-123")
        val replyStore = context.commentComposerDataStore()
        val postStore = context.postComposerDataStore()
        replyStore.edit { it[draftKey] = "NodeSeek reply" }
        postStore.edit { it[draftKey] = "NodeSeek post" }

        repeat(3) {
            assertSame(replyStore, context.commentComposerDataStore())
            assertSame(postStore, context.postComposerDataStore())
            assertEquals("NodeSeek reply", context.commentComposerDataStore().data.first()[draftKey])
            assertEquals("NodeSeek post", context.postComposerDataStore().data.first()[draftKey])
        }
    }

    @Test
    fun `NodeSeek database handle retains notes reading marks and positions`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databases = AndroidSiteDatabases(context)
        val database = databases.get(Site.NODESEEK)
        try {
            database.userNoteDao().upsert(UserNoteEntity(42, "NodeSeek note", 100))
            ReadingHistoryAccounts(database).apply {
                activateSession(true, 101)
                identify(101, 42)
            }
            database.readMarkDao().upsert(ReadMarkEntity(123, 100, 23, title = "NodeSeek thread"))
            database.readingPositionDao().upsert(ReadingPositionEntity(123, 3, "#23", 100))

            repeat(3) {
                assertSame(database, databases.get(Site.NODESEEK))
                assertEquals("NodeSeek note", databases.get(Site.NODESEEK).userNoteDao().observeAll().first().single().note)
                assertEquals("NodeSeek thread", database.readMarkDao().find(123)?.title)
                assertEquals("#23", database.readingPositionDao().find(123)?.floor)
            }
        } finally {
            database.close()
        }
    }
}
