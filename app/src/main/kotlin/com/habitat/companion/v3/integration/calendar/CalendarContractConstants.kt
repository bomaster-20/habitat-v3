package com.habitat.companion.v3.integration.calendar

import android.net.Uri
import android.provider.CalendarContract

/**
 * Verified Android `CalendarContract` constants with lazy `Uri` properties so pure-JVM
 * unit tests can verify constants without mocking `android.net.Uri`.
 */
object CalendarContractConstants {
    const val PERMISSION_READ_CALENDAR = "android.permission.READ_CALENDAR"
    const val PERMISSION_WRITE_CALENDAR = "android.permission.WRITE_CALENDAR"

    val CALENDARS_URI: Uri by lazy { CalendarContract.Calendars.CONTENT_URI }
    val INSTANCES_URI: Uri by lazy { CalendarContract.Instances.CONTENT_URI }
    val EVENTS_URI: Uri by lazy { CalendarContract.Events.CONTENT_URI }

    // Calendar metadata columns
    const val CAL_ID = "_id"
    const val CAL_DISPLAY_NAME = "calendar_displayName"
    const val CAL_ACCOUNT_NAME = "account_name"
    const val CAL_VISIBLE = "visible"
    const val CAL_ACCESS_LEVEL = "calendar_access_level"
    const val CAL_IS_PRIMARY = "isPrimary"
    const val CAL_COLOR = "calendar_color"
    const val ACCESS_CONTRIBUTOR_MIN = 500 // CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR

    // Recurring-expanded Instances columns (used for reads!)
    const val INST_EVENT_ID = "event_id"
    const val INST_CALENDAR_ID = "calendar_id"
    const val INST_TITLE = "title"
    const val INST_DESCRIPTION = "description"
    const val INST_LOCATION = "eventLocation"
    const val INST_BEGIN = "begin"
    const val INST_END = "end"
    const val INST_ALL_DAY = "allDay"
    const val INST_STATUS = "eventStatus"
    const val INST_SELF_ATTENDEE_STATUS = "selfAttendeeStatus"
    const val INST_SYNC_ID = "_sync_id"

    const val EVENT_STATUS_CANCELED = 2
    const val ATTENDEE_STATUS_DECLINED = 2

    // Lookback / lookahead window for Instances expansion
    const val SYNC_LOOKBACK_DAYS: Long = 7L
    const val SYNC_LOOKAHEAD_DAYS: Long = 60L
}
