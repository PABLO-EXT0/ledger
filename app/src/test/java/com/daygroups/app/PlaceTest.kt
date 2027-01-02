package com.daygroups.app

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import com.daygroups.app.alarm.AlarmService
import com.daygroups.app.alarm.ArmedStore
import com.daygroups.app.alarm.PlaceService
import com.daygroups.app.alarm.PlaceStore
import com.daygroups.app.alarm.PlaceWatch
import com.daygroups.app.domain.Armed
import com.daygroups.app.domain.PlaceAlarm
import com.daygroups.app.domain.PlaceAlarms
import com.daygroups.app.ui.LocalUndo
import com.daygroups.app.ui.OneDaySection
import com.daygroups.app.ui.PlaceScreen
import com.daygroups.app.ui.Undo
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.CardTheme
import com.daygroups.app.ui.theme.Look
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

class PlaceRulesTest {
    private val home = PlaceAlarm(PlaceAlarms.ID_BASE + 1, "Home", 30.0, 31.0, 300)

    @Test fun `distance between two points`() {
        assertEquals(111_195.0, PlaceAlarms.metres(0.0, 0.0, 1.0, 0.0), 200.0)
        assertEquals(0.0, PlaceAlarms.metres(30.0, 31.0, 30.0, 31.0), 0.001)
    }

    @Test fun `it rings on coming inside, and not on a rough guess`() {
        assertEquals(PlaceAlarms.Step.Stay, PlaceAlarms.step(home, 301.0, 10f))
        assertEquals(PlaceAlarms.Step.Arrived, PlaceAlarms.step(home, 299.0, 10f))
        assertEquals(PlaceAlarms.Step.Stay, PlaceAlarms.step(home, 100.0, 900f))
        assertEquals(PlaceAlarms.Step.Stay, PlaceAlarms.step(home.copy(active = false), 10.0, 10f))
    }

    @Test fun `set while there, it has to be left first`() {
        val here = home.copy(waiting = false)
        assertEquals(PlaceAlarms.Step.Stay, PlaceAlarms.step(here, 10.0, 10f))
        assertEquals(PlaceAlarms.Step.Stay, PlaceAlarms.step(here, 320.0, 50f))
        assertEquals(PlaceAlarms.Step.Left, PlaceAlarms.step(here, 400.0, 20f))
    }

    @Test fun `typed coordinates`() {
        assertEquals(30.0444 to 31.2357, PlaceAlarms.coordinates("30.0444, 31.2357"))
        assertEquals(-33.9 to 151.2, PlaceAlarms.coordinates(" (-33.9 151.2) "))
        assertNull(PlaceAlarms.coordinates("Tahrir Square"))
        assertNull(PlaceAlarms.coordinates("95, 10"))
    }

    @Test fun `history keeps starred places first and drops the oldest others`() {
        val many = (1..30).map { home.copy(id = PlaceAlarms.ID_BASE + it, active = false, used = it.toLong(), star = it == 1) }
        assertEquals(PlaceAlarms.ID_BASE + 1, PlaceAlarms.history(many).first().id)
        val kept = PlaceAlarms.trimmed(many + home.copy(id = PlaceAlarms.ID_BASE + 99))
        assertEquals(22, kept.size)
        assertTrue(kept.any { it.star })
        assertTrue(kept.any { it.active })
        assertFalse(kept.any { it.id == PlaceAlarms.ID_BASE + 2 })
        assertEquals(many, PlaceAlarms.fromJson(PlaceAlarms.toJson(many)))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlaceTest {
    private val looper get() = shadowOf(Looper.getMainLooper())
    private val app get() = RuntimeEnvironment.getApplication()

    private fun <T> io(block: suspend () -> T): T {
        val job = CoroutineScope(Dispatchers.IO).async { block() }
        while (!job.isCompleted) { looper.idle(); Thread.sleep(1) }
        return runBlocking { job.await() }
    }

    private fun idle(ms: Long) = repeat((ms / 16).toInt()) { looper.idleFor(16, TimeUnit.MILLISECONDS); if (it % 4 == 0) Thread.sleep(2) }

    private fun at(lat: Double, lon: Double) = Location(LocationManager.GPS_PROVIDER).apply {
        latitude = lat
        longitude = lon
        accuracy = 10f
        time = System.currentTimeMillis()
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
    }

    /** One test, as the database is opened once in a process. */
    @Test fun `watching, ringing, history and the screens`() {
        Repo.init(app)
        // Opened by an earlier test in the same process, the repository still holds that test's application.
        Repo::class.java.getDeclaredField("app").apply { isAccessible = true }.set(Repo, app)
        shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_BACKGROUND_LOCATION, Manifest.permission.POST_NOTIFICATIONS
        )
        shadowOf(app.getSystemService(LocationManager::class.java)).setLocationEnabled(true)
        warnsWhenLocationIsOff()
        ringsOnArrivalOnce()
        backupCarriesPlaces()
        pictures()
    }

    private fun service(): PlaceService = Robolectric.buildService(PlaceService::class.java).create().startCommand(0, 1).get()

    private fun warnings() = shadowOf(app.getSystemService(NotificationManager::class.java)).getNotification(45)

    private fun warnsWhenLocationIsOff() {
        val p = PlaceStore.save(app, PlaceAlarm(0, "Work", 30.1, 31.0, 300))
        val manager = shadowOf(app.getSystemService(LocationManager::class.java))
        manager.setLocationEnabled(false)
        val s = service()
        idle(100)
        assertNotNull(warnings())
        assertTrue(PlaceWatch.status.value.distances.isEmpty())
        manager.setLocationEnabled(true)
        s.onProviderEnabled(LocationManager.GPS_PROVIDER)
        assertNull(warnings())
        s.onDestroy()
        PlaceStore.remove(app, p.id)
    }

    private fun ringsOnArrivalOnce() {
        val p = PlaceStore.save(app, PlaceAlarm(0, "Home", 30.0, 31.0, 300))
        assertTrue(PlaceAlarms.isPlace(p.id))
        val s = service()
        s.onLocationChanged(at(30.05, 31.0))
        assertTrue(PlaceStore.get(app, p.id)!!.active)
        assertNull(ArmedStore.get(app, Armed.ALARM, p.id))
        assertEquals(5560.0, PlaceWatch.status.value.distances.getValue(p.id), 100.0)
        s.onLocationChanged(at(30.001, 31.0))
        assertFalse(PlaceStore.get(app, p.id)!!.active)
        assertEquals("Home", ArmedStore.get(app, Armed.ALARM, p.id)!!.label)
        // Arming everything again must not drop the ring that is about to sound.
        io { com.daygroups.app.alarm.AlarmScheduler.rescheduleAll(app) }
        assertNotNull(ArmedStore.get(app, Armed.ALARM, p.id) ?: ArmedStore.get(app, Armed.RINGING, p.id))
        assertEquals("Home", io { Repo.ringInfo(p.id) }!!.label)
        s.onDestroy()
        io { Repo.deletePlace(p.id) }
        assertNull(ArmedStore.get(app, Armed.ALARM, p.id))
    }

    private fun backupCarriesPlaces() {
        val p = PlaceStore.save(app, PlaceAlarm(0, "Gym", 30.2, 31.2, 100, active = false, star = true, used = 5))
        val json = io { Repo.exportJson() }
        PlaceStore.remove(app, p.id)
        io { Repo.importJson(json) }
        val back = PlaceStore.all(app).single { it.label == "Gym" }
        assertTrue(back.star)
        assertFalse(back.active)
    }

    private fun windows(): List<View> {
        val global = Class.forName("android.view.WindowManagerGlobal")
        val instance = global.getMethod("getInstance").invoke(null)
        @Suppress("UNCHECKED_CAST")
        return global.getDeclaredField("mViews").apply { isAccessible = true }.get(instance) as List<View>
    }

    private fun pictures() {
        val out = System.getenv("LOOK") ?: return
        ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16))
        ShadowChoreographer.setPaused(true)
        val dir = File(out).apply { mkdirs() }
        PlaceStore.all(app).forEach { PlaceStore.remove(app, it.id) }
        PlaceStore.save(app, PlaceAlarm(0, "Home", 30.0444, 31.2357, 300))
        PlaceStore.save(app, PlaceAlarm(0, "The station by the old bridge with a long name", 30.06, 31.25, 1000, active = false, star = true, used = 2))
        PlaceStore.save(app, PlaceAlarm(0, "Work", 30.07, 31.22, 3000, active = false, used = 3))
        val waiting = PlaceStore.all(app).first { it.active }
        for (theme in listOf(Look.SAND, Look.CLASSIC)) {
            Look.set(app, theme)
            fun shoot(name: String, size: String, content: @Composable () -> Unit) {
                RuntimeEnvironment.setQualifiers("+$size-xhdpi")
                val c = Robolectric.buildActivity(ComponentActivity::class.java).setup()
                c.get().setContent {
                    val scope = rememberCoroutineScope()
                    CompositionLocalProvider(LocalUndo provides remember { Undo(scope) }) {
                        CardTheme(Area.ALARMS.colors) { Box(Modifier.fillMaxSize().background(DgColors.Background)) { content() } }
                    }
                }
                idle(1200)
                val root = c.get().window.decorView
                val pic = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(pic)
                windows().forEach { it.draw(canvas) }
                File(dir, "$name-${theme.name.lowercase()}.png").outputStream().use { pic.compress(Bitmap.CompressFormat.PNG, 100, it) }
                c.pause().stop().destroy()
                idle(50)
            }
            shoot("places-list", "w390dp-h700dp") {
                Column(Modifier.padding(18.dp)) { OneDaySection(emptyList(), false, true, {}, {}) }
            }
            shoot("place-page", "w390dp-h844dp") { PlaceScreen(rememberNavController(), waiting.id) }
            shoot("place-page-small", "w360dp-h640dp") { PlaceScreen(rememberNavController(), 0) }
        }
    }
}
