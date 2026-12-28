package com.l1ttlehe11.netwatch

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LangTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    private fun strings(path: String): Map<String, String> =
        Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""").findAll(File(path).readText()).associate { it.groupValues[1] to it.groupValues[2] }

    /** У каждой строки есть перевод, и подстановки совпадают — иначе на одном из языков приложение упадёт. */
    @Test fun resourcesConsistent() {
        val en = strings("src/main/res/values/strings.xml")
        val ru = strings("src/main/res/values-ru/strings.xml")
        val zh = strings("src/main/res/values-zh-rCN/strings.xml")
        assertEquals("ключи en/ru", en.keys, ru.keys)
        assertEquals("ключи en/zh-CN", en.keys, zh.keys)
        val tok = Regex("""%%|%\d+\$[sd]|%[-+ 0#]*\d*(?:\.\d+)?[sdf]""")
        for ((k, v) in en) {
            val expected = tok.findAll(v).map { it.value }.toList()
            assertEquals("подстановки в $k (ru)", expected, tok.findAll(ru[k]!!).map { it.value }.toList())
            assertEquals("подстановки в $k (zh-CN)", expected, tok.findAll(zh[k]!!).map { it.value }.toList())
        }
        assertTrue(en.size > 500)
    }

    @Test fun switchingLanguageChangesText() {
        Lang.pin(ctx, "en")
        assertEquals("Home", Section.HOME.title); assertEquals("Speed", HKind.SPEED.label); assertEquals("Printer", PortInfo.guessKind(listOf(9100), false, false))
        assertEquals("Router 192.168.1.1 is online", tr(R.string.is_online, "Router", "192.168.1.1"))
        Lang.pin(ctx, "ru")
        assertEquals("Главная", Section.HOME.title); assertEquals("Скорость", HKind.SPEED.label); assertEquals("Принтер", PortInfo.guessKind(listOf(9100), false, false))
        Lang.pin(ctx, "zh-CN")
        assertEquals("首页", Section.HOME.title); assertEquals("测速", HKind.SPEED.label); assertEquals("打印机", PortInfo.guessKind(listOf(9100), false, false))
        assertEquals("路由器 192.168.1.1 已上线", tr(R.string.is_online, "路由器", "192.168.1.1"))
        assertEquals("今天", History.dayLabel(System.currentTimeMillis()))
        Lang.pin(ctx, "zh")
        assertEquals("首页", Section.HOME.title)
        assertEquals("Today", run { Lang.pin(ctx, "en"); History.dayLabel(System.currentTimeMillis()) })
    }

    @Test fun localeMatchingHandlesSimplifiedChinese() {
        assertEquals(Locale.forLanguageTag("zh-CN"), Lang.matchSupported(Locale.forLanguageTag("zh-CN")))
        assertEquals(Locale.forLanguageTag("zh-CN"), Lang.matchSupported(Locale.forLanguageTag("zh-Hans-CN")))
        assertEquals(Locale.forLanguageTag("zh-CN"), Lang.matchSupported(Locale.forLanguageTag("zh-SG")))
        assertNull(Lang.matchSupported(Locale.forLanguageTag("zh-TW")))
        assertNull(Lang.matchSupported(Locale.forLanguageTag("zh-Hant-HK")))
        assertEquals("ru", Lang.matchSupported(Locale.forLanguageTag("ru-RU"))?.language)
        assertNull(Lang.matchSupported(Locale.forLanguageTag("de-DE")))
    }

    @Test fun popularPortsRecognizedAcrossLanguages() {
        for (lang in listOf("en", "ru", "zh-CN")) {
            Lang.pin(ctx, lang)
            for (spec in listOf("popular", "популярные", "常用端口")) {
                assertTrue("$lang / $spec", PortInfo.isPopular(spec))
                assertEquals("$lang / $spec", PortInfo.popular, PortInfo.parse(spec))
            }
            assertFalse("$lang / 22,80", PortInfo.isPopular("22,80"))
            assertEquals("$lang / 22,80", listOf(22, 80), PortInfo.parse("22,80"))
        }
    }

    @Test fun dayLabelUsesChineseDateFormat() {
        val now = Calendar.getInstance().apply { set(2026, Calendar.JUNE, 15, 12, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        val sameYear = Calendar.getInstance().apply { set(2026, Calendar.MARCH, 5, 12, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        val prevYear = Calendar.getInstance().apply { set(2024, Calendar.MARCH, 5, 12, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis

        Lang.pin(ctx, "zh-CN")
        val zhSameYear = History.dayLabel(sameYear, now)
        val zhPrevYear = History.dayLabel(prevYear, now)
        assertTrue(zhSameYear, zhSameYear.startsWith("3月5日 "))
        assertEquals("2024年3月5日", zhPrevYear)

        Lang.pin(ctx, "en")
        assertEquals("5 March, Thursday", History.dayLabel(sameYear, now))
        assertEquals("5 March 2024", History.dayLabel(prevYear, now))
    }

    @Test fun updateNotesFollowLanguage() {
        val j = """{"versionCode":1,"versionName":"1","apk":"a","sha256":"0","notes":["Русский (старый формат)"],"notes_ru":["Русский"],"notes_en":["English"]}"""
        assertEquals(listOf("English"), UpdateInfo.parse(j, "en").notes)
        assertEquals(listOf("Русский"), UpdateInfo.parse(j, "ru").notes)
        assertEquals("неизвестный язык → английский", listOf("English"), UpdateInfo.parse(j, "de").notes)
        assertEquals("старый update.json", listOf("Только notes"), UpdateInfo.parse("""{"versionCode":1,"versionName":"1","apk":"a","sha256":"0","notes":["Только notes"]}""", "en").notes)
    }
}
