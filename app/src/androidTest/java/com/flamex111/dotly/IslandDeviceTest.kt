package com.flamex111.dotly

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.UiDevice
import androidx.test.core.app.ActivityScenario
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IslandDeviceTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val phone = UiDevice.getInstance(inst)
    private fun capture(name: String) {
        Thread.sleep(850)
        val dir = File(inst.targetContext.getExternalFilesDir(null), "screens")
        dir.mkdirs()
        check(phone.takeScreenshot(File(dir,"$name.png")))
    }
    @Test fun launch() {
        ActivityScenario.launch(MainActivity::class.java).use {
            capture("open")
            check(phone.currentPackageName == inst.targetContext.packageName)
        }
    }
}
