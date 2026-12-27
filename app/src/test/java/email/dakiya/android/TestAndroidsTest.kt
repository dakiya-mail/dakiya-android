package email.dakiya.android

import android.os.Build
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The versions of Android the tests run on. GitHub's checks fetch these once, by running this class, and keep them. */
private const val SCREENS = 34
private const val TARGET = 35

@RunWith(RobolectricTestRunner::class)
class TestAndroidsTest {
    @Test
    @Config(sdk = [SCREENS, TARGET])
    fun `each Android the tests run on starts`() {
        assertTrue(Build.VERSION.SDK_INT == SCREENS || Build.VERSION.SDK_INT == TARGET)
    }

    @Test
    fun `the Android a test gets when it names none is one of those kept`() {
        assertTrue("Add Android ${Build.VERSION.SDK_INT} to the versions above", Build.VERSION.SDK_INT in listOf(SCREENS, TARGET))
    }
}
