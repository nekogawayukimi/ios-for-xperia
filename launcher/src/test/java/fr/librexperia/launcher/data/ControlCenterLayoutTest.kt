package fr.librexperia.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ControlCenterLayoutTest {
    @Test fun defaultLayoutMatchesIos() {
        val p = ControlCenterLayout.pack(ControlCenterLayout.DEFAULT).associate { it.module to (it.col to it.row) }
        assertEquals(0 to 0, p[CcModule.Connectivity])
        assertEquals(2 to 0, p[CcModule.Media])
        assertEquals(0 to 2, p[CcModule.Toggles])
        assertEquals(2 to 2, p[CcModule.Brightness])
        assertEquals(3 to 2, p[CcModule.Volume])
        assertEquals(0 to 4, p[CcModule.Flashlight])
        assertEquals(3 to 4, p[CcModule.Calculator])
        assertEquals(5, ControlCenterLayout.rows(ControlCenterLayout.pack(ControlCenterLayout.DEFAULT)))
    }

    @Test fun smallModulesFillHoles() {
        val p = ControlCenterLayout.pack(listOf(CcModule.Flashlight, CcModule.Media, CcModule.Camera, CcModule.Timer))
        val pos = p.associate { it.module to (it.col to it.row) }
        assertEquals(0 to 0, pos[CcModule.Flashlight])
        assertEquals(1 to 0, pos[CcModule.Media])
        assertEquals(3 to 0, pos[CcModule.Camera])
        assertEquals(0 to 1, pos[CcModule.Timer])
    }

    @Test fun moveAndHitTest() {
        val order = ControlCenterLayout.move(ControlCenterLayout.DEFAULT, CcModule.Media, CcModule.Connectivity)
        assertEquals(CcModule.Media, order.first())
        val p = ControlCenterLayout.pack(order)
        assertEquals(CcModule.Media, ControlCenterLayout.at(p, 1, 1))
        assertEquals(CcModule.Connectivity, ControlCenterLayout.at(p, 2, 0))
        assertNull(ControlCenterLayout.at(p, 0, 9))
    }

    @Test fun decodeIsDefensive() {
        assertEquals(ControlCenterLayout.DEFAULT, ControlCenterLayout.decode(null))
        assertEquals(emptyList<CcModule>(), ControlCenterLayout.decode(""))
        assertEquals(listOf(CcModule.Camera, CcModule.Alarm), ControlCenterLayout.decode("Camera,Inconnu,Alarm,Camera"))
        val order = listOf(CcModule.Volume, CcModule.Media)
        assertEquals(order, ControlCenterLayout.decode(ControlCenterLayout.encode(order)))
    }
}
