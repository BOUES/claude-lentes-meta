package com.keonyrus.tupovision

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The calendar and contacts already on this phone, for Claude to look things up in. Read only: the
 * app does not even hold the permissions to change them. Each is off until the user turns it on.
 */
object PhoneData {
  const val CALENDAR = Manifest.permission.READ_CALENDAR
  const val CONTACTS = Manifest.permission.READ_CONTACTS

  private const val MAX_DAYS = 92L
  private const val MAX_EVENTS = 40
  private const val MAX_CONTACTS = 5
  private val DAY = DateTimeFormatter.ofPattern("EEEE yyyy-MM-dd", Locale.US)
  private val TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

  fun allowed(context: Context, permission: String) =
      context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

  fun calendarTool(context: Context) =
      ClaudeApi.DataTool(
          name = "read_calendar",
          description =
              "Reads the user's calendar on their phone: title, time and place of each event between two " +
                  "dates, both included. At most $MAX_DAYS days at a time.",
          inputs =
              mapOf(
                  "from" to "First day, YYYY-MM-DD",
                  "to" to "Last day, YYYY-MM-DD; leave out for a single day",
                  "search" to "Only events with this text in the title or place; leave out for all events",
              ),
          required = listOf("from"),
      ) { input ->
        val from = date(input["from"]) ?: return@DataTool "\"from\" must be a date like 2026-01-31."
        val to = if (input["to"].isNullOrBlank()) from else date(input["to"]) ?: return@DataTool "\"to\" must be a date like 2026-01-31."
        events(context, from, to, input["search"].orEmpty().trim())
      }

  fun contactsTool(context: Context) =
      ClaudeApi.DataTool(
          name = "find_contact",
          description = "Finds people in the contacts on the user's phone by name: phone numbers and email addresses.",
          inputs = mapOf("name" to "Name or part of it, as the user said it"),
          required = listOf("name"),
      ) { input ->
        val name = input["name"].orEmpty().trim()
        if (name.isEmpty()) "\"name\" is missing." else contacts(context, name)
      }

  private fun date(text: String?): LocalDate? = runCatching { LocalDate.parse(text.orEmpty().trim()) }.getOrNull()

  internal fun events(context: Context, from: LocalDate, to: LocalDate, search: String): String {
    if (to < from) return "\"to\" is before \"from\"."
    val last = minOf(to, from.plusDays(MAX_DAYS - 1))
    val zone = ZoneId.systemDefault()
    // A day more on each side: all-day events are stored in UTC, whatever the phone's time zone.
    val uri =
        Instances.CONTENT_URI.buildUpon().also {
          ContentUris.appendId(it, from.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
          ContentUris.appendId(it, last.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli())
        }.build()
    val columns = arrayOf(Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY, Instances.EVENT_LOCATION)
    val shown =
        "${Instances.VISIBLE} = 1 AND (${Events.STATUS} IS NULL OR ${Events.STATUS} != ${Events.STATUS_CANCELED})" +
            " AND (${Instances.SELF_ATTENDEE_STATUS} IS NULL OR " +
            "${Instances.SELF_ATTENDEE_STATUS} != ${Attendees.ATTENDEE_STATUS_DECLINED})"
    val lines = ArrayList<String>()
    val cursor =
        context.contentResolver.query(uri, columns, shown, null, "${Instances.BEGIN} ASC")
            ?: return "The calendar could not be read."
    cursor.use { row ->
      while (row.moveToNext()) {
        val title = row.getString(0).orEmpty().ifBlank { "(no title)" }
        val place = row.getString(4).orEmpty()
        if (search.isNotEmpty() && !title.contains(search, ignoreCase = true) && !place.contains(search, ignoreCase = true)) continue
        val allDay = row.getInt(3) == 1
        val at = if (allDay) ZoneOffset.UTC else zone
        val begin = Instant.ofEpochMilli(row.getLong(1)).atZone(at)
        val end = Instant.ofEpochMilli(row.getLong(2)).atZone(at)
        // An event that ends at midnight does not touch the next day.
        val lastDay = maxOf(begin.toLocalDate(), end.minusNanos(1).toLocalDate())
        if (begin.toLocalDate() > last || lastDay < from) continue
        val time =
            when {
              allDay && lastDay == begin.toLocalDate() -> "${DAY.format(begin)}, all day"
              allDay -> "${DAY.format(begin)} to ${DAY.format(lastDay)}, all day"
              lastDay == begin.toLocalDate() -> "${DAY.format(begin)} ${TIME.format(begin)}-${TIME.format(end)}"
              else -> "${DAY.format(begin)} ${TIME.format(begin)} to ${DAY.format(end)} ${TIME.format(end)}"
            }
        lines += "$time: $title" + if (place.isBlank()) "" else " (place: $place)"
      }
    }
    val range = if (last == from) "on $from" else "from $from to $last"
    if (lines.isEmpty()) return "No events $range."
    val more = if (lines.size > MAX_EVENTS) "\n${lines.size - MAX_EVENTS} more events not shown." else ""
    return "Events $range:\n" + lines.take(MAX_EVENTS).joinToString("\n") + more
  }

  internal fun contacts(context: Context, name: String): String {
    val people = LinkedHashMap<Long, String>()
    val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(name))
    val columns = arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
    val cursor =
        context.contentResolver.query(uri, columns, null, null, null) ?: return "The contacts could not be read."
    cursor.use { row -> while (row.moveToNext()) people[row.getLong(0)] = row.getString(1).orEmpty() }
    if (people.isEmpty()) return "Nobody called \"$name\" in the contacts."
    val more = if (people.size > MAX_CONTACTS) "\n${people.size - MAX_CONTACTS} more matches not shown." else ""
    return people.entries.take(MAX_CONTACTS).joinToString("\n") { (id, person) ->
      val phones =
          details(context, Phone.CONTENT_URI, arrayOf(Phone.NUMBER, Phone.TYPE, Phone.LABEL), Phone.CONTACT_ID, id) {
              type, label -> Phone.getTypeLabel(context.resources, type, label).toString()
          }
      val emails =
          details(context, Email.CONTENT_URI, arrayOf(Email.ADDRESS, Email.TYPE, Email.LABEL), Email.CONTACT_ID, id) {
              type, label -> Email.getTypeLabel(context.resources, type, label).toString()
          }
      "$person: " + (phones + emails).ifEmpty { listOf("no phone number or email") }.joinToString("; ")
    } + more
  }

  private fun details(
      context: Context,
      uri: Uri,
      columns: Array<String>,
      idColumn: String,
      id: Long,
      label: (Int, String?) -> String,
  ): List<String> {
    val found = LinkedHashMap<String, String>()
    context.contentResolver.query(uri, columns, "$idColumn = ?", arrayOf(id.toString()), null)?.use { row ->
      while (row.moveToNext()) {
        val value = row.getString(0).orEmpty()
        // The same number often comes from several accounts, written differently.
        if (value.isNotBlank()) found.putIfAbsent(value.filterNot { it in " -()" }, "${label(row.getInt(1), row.getString(2))} $value")
      }
    }
    return found.values.toList()
  }
}
