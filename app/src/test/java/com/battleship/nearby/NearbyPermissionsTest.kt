package com.battleship.nearby

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class NearbyPermissionsTest {
    private val p = "android.permission."
    private val bluetooth = listOf("${p}BLUETOOTH_SCAN", "${p}BLUETOOTH_ADVERTISE", "${p}BLUETOOTH_CONNECT")
    private val location = listOf("${p}ACCESS_COARSE_LOCATION", "${p}ACCESS_FINE_LOCATION")

    @Test
    fun eachAndroidVersionAsksOnlyForWhatNearbyNeedsThere() {
        for (sdk in 26..30) assertEquals(location, NearbyPermissions.forSdk(sdk))
        for (sdk in 31..32) assertEquals(bluetooth + location, NearbyPermissions.forSdk(sdk))
        for (sdk in 33..36) assertEquals(bluetooth + "${p}NEARBY_WIFI_DEVICES", NearbyPermissions.forSdk(sdk))
        assertEquals(
            bluetooth + "${p}NEARBY_WIFI_DEVICES" + "${p}ACCESS_LOCAL_NETWORK",
            NearbyPermissions.forSdk(37),
        )
    }

    @Test
    fun fromAndroid13OnNoLocationIsRequested() {
        for (sdk in 33..40) assertTrue(NearbyPermissions.forSdk(sdk).none { it.contains("LOCATION") })
    }

    /** Lo que se pide en tiempo de ejecución tiene que estar declarado para esa versión. */
    @Test
    fun everyRuntimePermissionIsDeclaredForItsVersion() {
        val declared = manifestPermissions()
        for (sdk in 26..40) for (permission in NearbyPermissions.forSdk(sdk)) {
            val entry = declared[permission] ?: error("$permission no está en el manifest")
            val max = entry.getAttribute("android:maxSdkVersion").toIntOrNull() ?: Int.MAX_VALUE
            assertTrue("$permission se pide en API $sdk pero el manifest lo limita a $max", sdk <= max)
        }
    }

    @Test
    fun scansDeclareNeverForLocationAndLocationStopsAtAndroid12() {
        val declared = manifestPermissions()
        for (name in listOf("BLUETOOTH_SCAN", "NEARBY_WIFI_DEVICES")) {
            assertEquals("neverForLocation", declared.getValue("$p$name").getAttribute("android:usesPermissionFlags"))
        }
        for (name in location) assertEquals("32", declared.getValue(name).getAttribute("android:maxSdkVersion"))
    }

    private fun manifestPermissions(): Map<String, Element> {
        val file = listOf("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml").map(::File).first { it.isFile }
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).getElementsByTagName("uses-permission")
        return (0 until nodes.length).map { nodes.item(it) as Element }.associateBy { it.getAttribute("android:name") }
    }
}
