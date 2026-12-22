package io.github.xiaohaoz1.jiarenxia.ui.common

import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 验证外部跳转目标，不实际启动其他应用。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GuardianLinkTest {
    private var opened: Intent? = null
    private val context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
        override fun startActivity(intent: Intent) { opened = intent }
    }

    @Test fun detailsOpenWebsite() {
        assertTrue(openGuardian(context, false))
        assertEquals(Intent.ACTION_VIEW, opened?.action)
        assertEquals(GUARDIAN_PAGE_URL, opened?.dataString)
    }

    @Test fun removedAppDoesNotOpenBrowser() {
        assertFalse(openGuardian(context, true))
        assertNull(opened)
    }

    @Test fun installedAppOpensLauncher() {
        val pkg = "com.jiarenxia.guardian"
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg)
        shadowOf(context.packageManager).addResolveInfoForIntent(launcher, ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = pkg
                name = "$pkg.MainActivity"
                applicationInfo = ApplicationInfo().apply { packageName = pkg }
            }
        })
        assertTrue(openGuardian(context, true))
        assertEquals(pkg, opened?.component?.packageName)
    }
}
