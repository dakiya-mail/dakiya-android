package email.dakiya.android.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

/** Times typed in French, Hindi and Punjabi, read as the web reads them (the same cases as apps/web/src/lib/lib.test.ts). */
class TypedWhenLanguagesTest {
    // Monday 12 October 2026, 15:20.
    private val now = LocalDateTime.of(2026, 10, 12, 15, 20)
    private fun at(text: String, lang: String = "en") = parseWhen(text, now, true, lang)?.toString()?.replace('T', ' ')

    @Test
    fun readsTheNightTheDayAfterTomorrowAndAClockByThePartOfTheDay() {
        assertEquals("2026-10-13 20:00", at("tomorrow night"))
        assertEquals("2026-10-14 08:00", at("day after tomorrow"))
        assertEquals("2026-10-13 19:00", at("tomorrow evening 7:00"))
        assertEquals("2026-10-13 09:30", at("tomorrow morning 9:30"))
        assertEquals("2026-10-12 23:00", at("tonight 11:00"))
        assertEquals("2026-10-13 02:00", at("tonight 2:00"))
        assertEquals("2026-10-13 07:00", at("evening 7am"))
    }

    @Test
    fun readsTheHintsAsTranslated() {
        assertEquals("2026-10-13 09:00", at("demain 9 h", "fr"))
        assertEquals("2026-10-16 14:30", at("vendredi 14 h 30", "fr"))
        assertEquals("2026-10-12 17:20", at("dans 2 heures", "fr"))
        assertEquals("2026-10-13 09:00", at("कल सुबह 9 बजे", "hi"))
        assertEquals("2026-10-16 14:30", at("शुक्रवार 14:30", "hi"))
        assertEquals("2026-10-12 17:20", at("2 घंटे में", "hi"))
        assertEquals("2026-10-13 09:00", at("ਕੱਲ੍ਹ ਸਵੇਰੇ 9 ਵਜੇ", "pa"))
        assertEquals("2026-10-16 14:30", at("ਸ਼ੁੱਕਰਵਾਰ 14:30", "pa"))
        assertEquals("2026-10-12 17:20", at("2 ਘੰਟਿਆਂ ਵਿੱਚ", "pa"))
    }

    @Test
    fun readsFrench() {
        assertEquals("2026-10-12 18:00", at("Aujourd’hui à 18h", "fr"))
        assertEquals("2026-10-14 08:00", at("après-demain", "fr"))
        assertEquals("2026-10-23 08:00", at("vendredi prochain", "fr"))
        assertEquals("2026-10-19 08:00", at("la semaine prochaine", "fr"))
        assertEquals("2026-10-17 08:00", at("ce week-end", "fr"))
        assertEquals("2026-10-12 18:00", at("ce soir", "fr"))
        assertEquals("2026-10-13 19:00", at("demain 7 h du soir", "fr"))
        assertEquals("2026-12-01 12:00", at("le 1er décembre à midi", "fr"))
        assertEquals("2026-10-20 15:30", at("20 oct 15h30", "fr"))
        assertEquals("2026-10-12 15:50", at("dans une demi-heure", "fr"))
        assertEquals("2026-10-15 15:20", at("dans 3 jours", "fr"))
        assertEquals("2026-10-13 09:00", at("mar 9h", "fr"))
    }

    @Test
    fun readsHindiWithItsDigitsAndFractionsOfTheHour() {
        assertEquals("2026-10-14 19:00", at("परसों शाम 7 बजे", "hi"))
        assertEquals("2026-10-13 00:00", at("आज रात 12 बजे", "hi"))
        assertEquals("2026-10-23 08:00", at("अगले शुक्रवार", "hi"))
        assertEquals("2026-10-19 08:00", at("अगले हफ़्ते", "hi"))
        assertEquals("2026-10-20 15:30", at("२० अक्टूबर को साढ़े ३ बजे", "hi"))
        assertEquals("2026-10-20 15:30", at("20 अक्टूबर को दोपहर साढ़े 3 बजे", "hi"))
        assertEquals("2026-10-13 08:45", at("कल पौने 9 बजे", "hi"))
        assertEquals("2026-10-12 15:50", at("आधे घंटे में", "hi"))
        assertEquals("2026-10-19 15:20", at("1 हफ्ते बाद", "hi"))
    }

    @Test
    fun readsPunjabi() {
        assertEquals("2026-10-14 14:00", at("ਪਰਸੋਂ ਦੁਪਹਿਰ 2 ਵਜੇ", "pa"))
        assertEquals("2026-10-23 08:00", at("ਅਗਲੇ ਸ਼ੁੱਕਰਵਾਰ", "pa"))
        assertEquals("2026-10-12 18:30", at("ਸ਼ਾਮ ਸਾਢੇ 6 ਵਜੇ", "pa"))
        assertEquals("2026-10-20 08:00", at("੨੦ ਅਕਤੂਬਰ", "pa"))
        assertEquals("2026-10-15 15:20", at("3 ਦਿਨਾਂ ਬਾਅਦ", "pa"))
    }

    @Test
    fun readsHindiAndPunjabiInLatinLetters() {
        assertEquals("2026-10-13 09:00", at("kal subah 9 baje", "hi"))
        assertEquals("2026-10-14 19:00", at("Parso shaam 7 bje", "hi"))
        assertEquals("2026-10-12 17:20", at("2 ghante me", "hi"))
        assertEquals("2026-10-12 15:50", at("aadhe ghante mein", "hi"))
        assertEquals("2026-10-23 08:00", at("agle shukravar", "hi"))
        assertEquals("2026-10-19 08:00", at("agle hafte", "hi"))
        assertEquals("2026-10-20 15:30", at("20 aktubar ko dopahar sadhe 3 baje", "hi"))
        assertEquals("2026-10-12 22:00", at("aaj raat 10 baje", "hi"))
        assertEquals("2026-10-13 08:45", at("kal paune 9 baje", "hi"))
        assertEquals("2026-10-13 14:30", at("dhai baje", "hi"))
        assertEquals("2026-10-15 15:20", at("3 din baad", "hi"))
        assertEquals("2026-10-13 09:00", at("kall savere 9 vaje", "pa"))
        assertEquals("2026-10-12 17:20", at("2 ghanteyan vich", "pa"))
        assertEquals("2026-10-22 18:00", at("agle veervar sham 6 waje", "pa"))
        assertEquals("2026-10-12 23:00", at("ajj raati 11 vaje", "pa"))
        assertEquals("2026-10-14 13:15", at("parson dupehar sava 1 vaje", "pa"))
        assertEquals("2026-10-19 15:20", at("ik hafte baad", "pa"))
        assertNull(at("kal 9 baje"))
    }

    @Test
    fun readsAnHourOnTheClocksFaceAsPeopleMeanIt() {
        // With no part of the day: 1 to 6 the afternoon, 12 noon, 7 to 11 the morning on a day named or else whichever
        // comes round next. A clock written with a colon is read as it is.
        val late = LocalDateTime.of(2026, 10, 12, 22, 0)
        assertEquals("2026-10-13 15:15", at("sava 3 baje", "hi"))
        assertEquals("2026-10-12 20:00", at("8 baje", "hi"))
        assertEquals("2026-10-13 08:00", at("kal 8 baje", "hi"))
        assertEquals("2026-10-13 15:00", at("kal 3 baje", "hi"))
        assertEquals("2026-10-13 12:00", at("12 baje", "hi"))
        assertEquals("2026-10-13 09:00", parseWhen("9 बजे", late, true, "hi")?.toString()?.replace('T', ' '))
        assertEquals("2026-10-12 23:00", parseWhen("11 baje", late, true, "hi")?.toString()?.replace('T', ' '))
        assertEquals("2026-10-12 16:45", at("paune 5 vaje", "pa"))
        assertEquals("2026-10-15 14:00", at("veervar 2 vaje", "pa"))
        assertEquals("2026-10-12 20:00", at("8 h", "fr"))
        assertEquals("2026-10-13 15:00", at("demain 3 h", "fr"))
        assertEquals("2026-10-13 14:00", at("14 h", "fr"))
        assertEquals("2026-10-13 03:15", at("3:15", "hi"))
        assertEquals("2026-10-13 03:15", at("3:15", "en"))
    }

    @Test
    fun readsEnglishInEachAndAnotherLanguageOnlyInItsOwn() {
        assertEquals("2026-10-13 09:00", at("tomorrow 9am", "fr"))
        assertEquals("2026-10-12 17:20", at("in 2 hours", "hi"))
        assertNull(at("demain"))
        assertEquals("2027-03-12 08:00", at("mar 12"))
    }
}
