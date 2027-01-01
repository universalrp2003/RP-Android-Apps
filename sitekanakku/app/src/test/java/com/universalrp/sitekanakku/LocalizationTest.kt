package com.universalrp.sitekanakku

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalizationTest {
    @Test
    fun tamilManagementActionsAndHeadingsAreConcise() {
        val expected = mapOf(
            "rolesAndRates" to "வேலை வகைகள் & தினசரி கூலி",
            "editRole" to "திருத்து",
            "editMaistry" to "திருத்து",
            "editSite" to "திருத்து",
            "archive" to "மறை",
            "archived" to "காப்பகம்",
            "addRole" to "+ புதிய வேலை வகை சேர்",
            "roleWise" to "வேலை வகை வாரியாக",
            "workerDays" to "மொத்த ஆள் நாட்கள்",
            "exportPdf" to "PDF சேமி / பகிர்",
            "call" to "அழை",
        )
        expected.forEach { (key, tamil) ->
            assertEquals(key, tamil, L10n.get(AppLanguage.TAMIL, key))
        }
    }

    @Test
    fun tamilDailyRateUsesSingularDay() {
        val rate = Money.format(1100.0) + " / " + L10n.get(AppLanguage.TAMIL, "day")
        assertEquals("₹1,100 / நாள்", rate)
        assertFalse(rate.contains("நாட்கள்"))
    }

    @Test
    fun tamilDateAndNavigationLabelsDoNotWrapUnnecessarily() {
        assertEquals("தொடக்கத் தேதி:", L10n.get(AppLanguage.TAMIL, "from"))
        assertEquals("முடிவுத் தேதி:", L10n.get(AppLanguage.TAMIL, "to"))
        assertEquals(
            listOf("வருகை", "கணக்கு", "சைட்கள்", "மேஸ்திரி", "அமைப்பு"),
            listOf("navToday", "navSettlement", "navSites", "navSetup", "navSettings")
                .map { L10n.get(AppLanguage.TAMIL, it) },
        )
    }

    @Test
    fun businessProfileLabelsAreBilingualAndOptionalMarkersStayInInputHints() {
        assertEquals(
            "நிறுவனம் / உரிமையாளர் பெயர்",
            L10n.get(AppLanguage.TAMIL, "businessOwnerName"),
        )
        assertEquals("தொலைபேசி / முகவரி", L10n.get(AppLanguage.TAMIL, "businessContact"))
        assertEquals("Business / Owner Name", L10n.get(AppLanguage.ENGLISH, "businessOwnerName"))
        assertEquals("Phone / Address", L10n.get(AppLanguage.ENGLISH, "businessContact"))

        assertTrue(L10n.get(AppLanguage.TAMIL, "clientName").contains("(விருப்பம்)"))
        assertTrue(L10n.get(AppLanguage.TAMIL, "location").contains("(விருப்பம்)"))
        assertTrue(L10n.get(AppLanguage.TAMIL, "phone").contains("(விருப்பம்)"))
        assertFalse(L10n.get(AppLanguage.TAMIL, "client").contains("(விருப்பம்)"))
        assertFalse(L10n.get(AppLanguage.TAMIL, "locationLabel").contains("(விருப்பம்)"))
        assertFalse(L10n.get(AppLanguage.TAMIL, "phoneLabel").contains("(விருப்பம்)"))
    }
}
