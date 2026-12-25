package com.keonyrus.tupovision

import android.content.ContentUris
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import androidx.test.platform.app.InstrumentationRegistry
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/** Against the real calendar and contacts of an emulator; never on a phone with somebody's data. */
class PhoneDataTest {
  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val context = instrumentation.targetContext
  private val resolver = context.contentResolver
  private val day = LocalDate.of(2031, 3, 12)
  private val zone = ZoneId.systemDefault()
  private var calendar: Uri? = null
  private var person: Uri? = null

  private fun sync(uri: Uri) =
      uri.buildUpon()
          .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
          .appendQueryParameter(Calendars.ACCOUNT_NAME, "prueba")
          .appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
          .build()

  @Before
  fun start() {
    assumeTrue(Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish"))
    instrumentation.uiAutomation.adoptShellPermissionIdentity(
        "android.permission.READ_CALENDAR", "android.permission.WRITE_CALENDAR",
        "android.permission.READ_CONTACTS", "android.permission.WRITE_CONTACTS",
    )
  }

  @After
  fun stop() {
    calendar?.let { resolver.delete(sync(it), null, null) }
    person?.let { resolver.delete(it, null, null) }
    instrumentation.uiAutomation.dropShellPermissionIdentity()
  }

  private fun event(title: String, from: Long, to: Long, allDay: Boolean = false, mine: Int? = null) {
    val values = ContentValues().apply {
      put(Events.CALENDAR_ID, ContentUris.parseId(calendar!!))
      put(Events.TITLE, title)
      put(Events.DTSTART, from)
      put(Events.DTEND, to)
      put(Events.ALL_DAY, if (allDay) 1 else 0)
      put(Events.EVENT_TIMEZONE, if (allDay) "UTC" else zone.id)
      if (title == "Dentista") put(Events.EVENT_LOCATION, "Centro")
      mine?.let { put(Events.SELF_ATTENDEE_STATUS, it) }
    }
    checkNotNull(resolver.insert(sync(Events.CONTENT_URI), values))
  }

  @Test
  fun readsTheCalendar() {
    calendar = resolver.insert(
        sync(Calendars.CONTENT_URI),
        ContentValues().apply {
          put(Calendars.ACCOUNT_NAME, "prueba")
          put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
          put(Calendars.NAME, "prueba")
          put(Calendars.CALENDAR_DISPLAY_NAME, "prueba")
          put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER)
          put(Calendars.OWNER_ACCOUNT, "prueba")
          put(Calendars.VISIBLE, 1)
          put(Calendars.SYNC_EVENTS, 1)
        },
    )
    fun at(date: LocalDate, hour: Int) = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
    fun utc(date: LocalDate) = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    event("Dentista", at(day, 10), at(day, 11))
    event("Cumple", utc(day), utc(day.plusDays(1)), allDay = true)
    event("Ayer todo el día", utc(day.minusDays(1)), utc(day), allDay = true)
    event("Feriado", utc(day.plusDays(1)), utc(day.plusDays(2)), allDay = true)
    event("Rechazada", at(day, 12), at(day, 13), mine = 2)

    val one = PhoneData.events(context, day, day, "")
    assertTrue(one, one.contains("2031-03-12 10:00-11:00: Dentista (place: Centro)"))
    assertTrue(one, one.contains("Wednesday 2031-03-12, all day: Cumple"))
    listOf("Ayer", "Feriado", "Rechazada").forEach { assertFalse(one, one.contains(it)) }
    assertTrue(PhoneData.events(context, day, day.plusDays(1), "").contains("Feriado"))
    val found = PhoneData.events(context, day.minusDays(5), day.plusDays(5), "dentista")
    assertTrue(found, found.contains("Dentista") && !found.contains("Cumple"))
    assertTrue(PhoneData.events(context, day.plusDays(9), day.plusDays(9), "").startsWith("No events"))
  }

  @Test
  fun findsAContact() {
    person = resolver.insert(RawContacts.CONTENT_URI, ContentValues().apply {
      putNull(RawContacts.ACCOUNT_NAME)
      putNull(RawContacts.ACCOUNT_TYPE)
    })
    val id = ContentUris.parseId(person!!)
    resolver.insert(Data.CONTENT_URI, ContentValues().apply {
      put(Data.RAW_CONTACT_ID, id)
      put(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
      put(StructuredName.DISPLAY_NAME, "Zoé Pruébez")
    })
    resolver.insert(Data.CONTENT_URI, ContentValues().apply {
      put(Data.RAW_CONTACT_ID, id)
      put(Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE)
      put(Phone.NUMBER, "555 0100")
      put(Phone.TYPE, Phone.TYPE_MOBILE)
    })
    val found = PhoneData.contacts(context, "zoe")
    assertTrue(found, found.contains("Zoé Pruébez") && found.contains("555 0100"))
    assertTrue(PhoneData.contacts(context, "Nadiexyz").startsWith("Nobody"))
  }
}
