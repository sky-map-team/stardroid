/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.analytics

/**
 * Event, parameter, and user-property names, v1's `AnalyticsInterface` constants verbatim —
 * renaming any of these would fork the GA4 event stream. v1 names not ported: the
 * `PREFERENCE_BUTTON_*` pair (v2 has no `PreferencesButton`; layer toggles are
 * [LAYER_TOGGLED_EVENT]) and the `MAP_LOAD_*` set (no Geoapify map preview in v2).
 */
object AnalyticsEvents {
    // User properties. Firebase rejects names over 24 characters.
    const val NEW_USER = "new_user_prop"
    const val DEVICE_SENSORS = "device_sensors_prop"
    const val DEVICE_SENSORS_NONE = "none"
    const val DEVICE_SENSORS_ACCELEROMETER = "accel"
    const val DEVICE_SENSORS_GYRO = "gyro"
    const val DEVICE_SENSORS_MAGNETIC = "mag"
    const val DEVICE_SENSORS_ROTATION = "rot"
    const val HAS_GYRO = "has_gyro_prop"
    const val HAS_ROTATION_VECTOR = "has_rotation_vector_prop"
    const val FIRST_INSTALL_VERSION = "first_install_ver_prop"
    const val USER_LOCALE = "user_locale_prop"
    const val COMPLETED_WARM_WELCOME = "warm_welcome_done_prop"

    // The backend actually drawing the sky ("gles1"/"gles3"), after any fallback.
    const val RENDERER_BACKEND = "renderer_backend_prop"

    // Startup gates.
    const val TOS_ACCEPTED_EVENT = "TOS_accepted_ev"
    const val TOS_REJECTED_EVENT = "TOS_rejected_ev"

    // The start-of-session snapshot.
    const val START_EVENT = "start_up_event_ev"
    const val START_EVENT_HOUR = "local_hour"
    const val START_EVENT_DAY_OF_WEEK = "day_of_week"
    const val START_EVENT_NIGHT_MODE = "night_mode_on"
    const val START_EVENT_SENSOR_PATH = "sensor_path"
    const val SENSOR_PATH_ROTATION_VECTOR = "rotation_vector"
    const val SENSOR_PATH_ACCEL_MAG = "accel_mag"
    const val SENSOR_PATH_NONE = "none"

    // Issue #1033: how many users are on legacy 3-button nav (relevant to whether we invest in
    // porting v1's hide-nav-bar-on-tap behavior, and orthogonal to the nav-bar color fix).
    const val START_EVENT_NAV_MODE = "navigation_mode"
    const val NAV_MODE_THREE_BUTTON = "three_button"
    const val NAV_MODE_TWO_BUTTON = "two_button"
    const val NAV_MODE_GESTURE = "gesture"
    const val NAV_MODE_UNKNOWN = "unknown"

    // Session length, bucketed on the map screen's foreground time.
    const val SESSION_LENGTH_EVENT = "session_length_ev"
    const val SESSION_LENGTH_TIME_VALUE = "session_length"
    const val SESSION_BUCKET = "session_bucket"

    // Map chrome.
    const val MENU_ITEM_EVENT = "menu_item_pressed_ev"
    const val MENU_ITEM_EVENT_VALUE = "menu_item"
    const val TOGGLED_NIGHT_MODE_LABEL = "night_mode"
    const val SEARCH_REQUESTED_LABEL = "search_requested"
    const val SHARE_SKY_LABEL = "share_sky"
    const val SETTINGS_OPENED_LABEL = "settings_opened"
    const val HELP_OPENED_LABEL = "help_opened"
    const val WHATS_NEW_OPENED_LABEL = "whats_new_opened"
    const val SUPPORT_OPENED_LABEL = "support_opened"
    const val TUTORIAL_OPENED_LABEL = "tutorial_opened"
    const val CALIBRATION_OPENED_LABEL = "calibration_opened"
    const val TIME_TRAVEL_OPENED_LABEL = "time_travel_opened"
    const val GALLERY_OPENED_LABEL = "gallery_opened"
    const val TONIGHT_OPENED_LABEL = "tonight_opened"
    const val LOCATION_OPENED_LABEL = "location_opened"
    const val WIDGETS_OPENED_LABEL = "widgets_opened"
    const val DIAGNOSTICS_OPENED_LABEL = "diagnostics_opened"

    // On the calibration_opened menu item. Not "source": that clashes with GA4's traffic source.
    const val CALIBRATION_SOURCE = "calibration_source"
    const val CALIBRATION_SOURCE_DIAGNOSTICS = "diagnostics"
    const val CALIBRATION_SOURCE_HELP = "help"
    const val CALIBRATION_SOURCE_SNACKBAR = "snackbar"

    // The Tonight sheet (D151): where it was opened from, and which of its buttons are tapped.
    const val TONIGHT_SHEET_OPENED_EVENT = "tonight_sheet_opened_ev"
    const val TONIGHT_SOURCE = "tonight_source"
    const val TONIGHT_SOURCE_MENU = "menu"
    const val TONIGHT_SOURCE_WIDGET = "widget"
    const val TONIGHT_SOURCE_NOTIFICATION = "notification"
    const val TONIGHT_SOURCE_LINK = "link"
    const val TONIGHT_ACTION_EVENT = "tonight_action_ev"
    const val TONIGHT_ACTION = "tonight_action"
    const val TONIGHT_ACTION_FIND = "find"
    const val TONIGHT_ACTION_CARD = "card"
    const val TONIGHT_ACTION_PICK_FIND = "pick_find"
    const val TONIGHT_ACTION_PICK_CARD = "pick_card"
    const val TONIGHT_ACTION_COMING_UP = "coming_up"

    // The share icon was tapped. No parameters: the card has no single object, and it must carry
    // no location or contents.
    const val TONIGHT_SHARE_EVENT = "tonight_share_ev"

    // Support screen: which way of helping was tapped. Counts only, no identifiers.
    const val SUPPORT_ACTION_EVENT = "support_action_ev"
    const val SUPPORT_ACTION_VALUE = "support_action"
    const val SUPPORT_ACTION_GITHUB_STAR = "github_star"
    const val SUPPORT_ACTION_ISSUES = "issues"
    const val SUPPORT_ACTION_SHARE = "share"
    const val SUPPORT_ACTION_BMAC = "bmac"
    const val SUPPORT_ACTION_TIP = "tip"
    const val SUPPORT_ACTION_RATE = "rate"

    // Taps on the What's New dialog's support ask, kept apart from the Support screen's own.
    const val SUPPORT_ACTION_BMAC_WHATS_NEW = "bmac_whats_new"
    const val SUPPORT_ACTION_SUPPORT_WHATS_NEW = "support_whats_new"

    const val WHATS_NEW_SHOWN_EVENT = "whats_new_shown_ev"

    const val MANUAL_MODE_TOGGLED_EVENT = "manual_mode_toggled_ev"
    const val MANUAL_MODE_ENABLED = "enabled"
    const val HORIZON_LEVEL_TOGGLED_EVENT = "horizon_level_toggled_ev"
    const val HORIZON_LEVEL_TOGGLED_VALUE = "enabled"

    // Home-screen widgets (D75). Added/removed fire from the receivers' onEnabled/onDisabled, so
    // they count the first instance of a type being placed and the last being removed — however
    // it got there, including the launcher's own picker — not every instance. Pin-requested
    // fires from the in-app Add widget button and says nothing about whether the user confirmed
    // the system dialog. Comparing it against widget_added gives a request-to-placement rate
    // that reads low for users who already have that widget, since their second instance
    // never raises widget_added. The param is pin_source, not source, to stay clear of GA4's
    // built-in traffic-source name.
    const val WIDGET_ADDED_EVENT = "widget_added_ev"
    const val WIDGET_REMOVED_EVENT = "widget_removed_ev"
    const val WIDGET_PIN_REQUESTED_EVENT = "widget_pin_requested_ev"
    const val WIDGET_TYPE = "widget"

    // Diagnostics "Fetch experiment flags now" button (Remote Config, gms only). Outcome is
    // updated / unchanged / failed, so a rise in failures shows up in the aggregate.
    const val EXPERIMENT_FETCH_REQUESTED_EVENT = "experiment_fetch_requested_ev"
    const val EXPERIMENT_FETCH_OUTCOME = "fetch_outcome"
    const val EXPERIMENT_FETCH_OUTCOME_UPDATED = "updated"
    const val EXPERIMENT_FETCH_OUTCOME_UNCHANGED = "unchanged"
    const val EXPERIMENT_FETCH_OUTCOME_FAILED = "failed"

    // Remote announcements: shown fires once per message per interruptive surface.
    const val ANNOUNCEMENT_SHOWN_EVENT = "announcement_shown_ev"
    const val ANNOUNCEMENT_DISMISSED_EVENT = "announcement_dismissed_ev"
    const val ANNOUNCEMENT_ID = "announcement_id"
    const val ANNOUNCEMENT_SURFACE = "announcement_surface"
    const val WIDGET_TYPE_MOON = "moon"
    const val WIDGET_TYPE_TONIGHT = "tonight"
    const val WIDGET_TYPE_COUNTDOWN = "countdown"
    const val WIDGET_TYPE_UNKNOWN = "unknown"
    const val WIDGET_PIN_SOURCE = "pin_source"
    const val WIDGET_PIN_SOURCE_MOON_CARD = "moon_card"
    const val WIDGET_PIN_SOURCE_SUN_CARD = "sun_card"
    const val WIDGET_PIN_SOURCE_WIDGETS_SHEET = "widgets_sheet"
    const val WIDGET_PIN_SOURCE_TONIGHT_SHEET = "tonight_sheet"
    const val WIDGET_PIN_OUTCOME = "pin_outcome"
    const val WIDGET_PIN_DIALOG_SHOWN = "dialog_shown"
    const val WIDGET_PIN_UNSUPPORTED = "unsupported"

    // Satellite element fetches (D92). These two are not telemetry for its own sake: CelesTrak's
    // usage policy requires clients to report non-200 responses to a human, and we cannot see
    // individual devices' logs, so the aggregate is what stands in for that. Together they are
    // what would tell us a retry bug is loose in production *before* anyone gets firewalled.
    const val SATELLITE_FETCH_FAILED_EVENT = "satellite_fetch_failed"
    const val SATELLITE_FETCH_HTTP_CODE = "http_code"

    // http_code for a timeout that opened or extended the circuit: no response, so no status.
    // Keep equal in tools/satellite-alerts/Code.gs and tools/satellite_alerts.py.
    const val SATELLITE_FETCH_TIMEOUT_CODE = "timeout"
    const val SATELLITE_FETCH_CIRCUIT_OPENED = "circuit_opened"
    const val SATELLITE_FETCH_CIRCUIT_OPEN_UNTIL = "circuit_open_until"

    // Fires on every successful download. Builds before 2.4.0 (and the 2.4.0 beta) sampled 1 in
    // 100; the alert tools in tools/ no longer scale the count.
    const val SATELLITE_FETCH_OK_EVENT = "satellite_fetch_ok"

    const val SATELLITE_CIRCUIT_CLOSED_EVENT = "satellite_circuit_closed"
    const val SATELLITE_CIRCUIT_OPEN_HOURS = "open_hours"

    // One per failed cloud forecast request, with no parameters (cloud-forecast.md §7).
    const val CLOUD_FORECAST_FAILED_EVENT = "cloud_forecast_failed_ev"

    // Search (SEARCH_EVENT/SEARCH_TERM mirror Firebase's built-in names).
    // SEARCH_TERM is the resolved target name on success, the typed text on failure.
    // SEARCH_QUERY is the typed text, success events only. Both are normalised.
    const val SEARCH_EVENT = "search"
    const val SEARCH_TERM = "search_term"
    const val SEARCH_QUERY = "search_query"
    const val SEARCH_SUCCESS = "search_success"

    // Where in the search view the target was picked (search.md, decision 7). Fixed values, no
    // user text. Absent when no search view was involved: a time-travel preset, Tonight's Find,
    // an info card's see-also.
    const val SEARCH_SOURCE = "search_source"
    const val SEARCH_SOURCE_TYPED = "typed"
    const val SEARCH_SOURCE_RECENT = "recent"
    const val SEARCH_SOURCE_BROWSE = "browse"
    const val SEARCH_SOURCE_UP_NOW = "up_now"
    const val SEARCH_SOURCE_SAVED = "saved"
    const val SEARCH_SOURCE_DID_YOU_MEAN = "did_you_mean"
    const val SEARCH_FAILED_EVENT = "search_failed_ev"

    // Why a search failed. Fixed values, no user text.
    const val SEARCH_FAIL_REASON = "fail_reason"
    const val SEARCH_FAIL_NO_HITS = "no_hits"
    const val SEARCH_FAIL_NO_POSITION = "no_position"
    const val SEARCH_FAIL_SATELLITE_UNTRACKED = "satellite_untracked"

    // A caught exception from the catalog query itself (issue #1003), distinct from
    // [SEARCH_FAILED_EVENT]'s "the query legitimately matched nothing". Same rationale as the
    // satellite-fetch events above: no per-device stack trace, so the aggregate count by
    // [SEARCH_QUERY_ERROR_TYPE] is what would surface a systemic bug in production.
    const val SEARCH_QUERY_ERROR_EVENT = "search_query_error_ev"
    const val SEARCH_QUERY_ERROR_TYPE = "error_type"
    const val OBJECT_LOCKED_EVENT = "object_locked_ev"
    const val OBJECT_LOCKED_NAME = "object_name"
    const val OBJECT_LOCKED_MODE = "mode"
    const val OBJECT_LOCKED_MODE_AUTO = "auto"
    const val OBJECT_LOCKED_MODE_MANUAL = "manual"

    // The search ring first landing on its target (search.md), at most once per search. It
    // shares OBJECT_LOCKED_NAME and OBJECT_LOCKED_MODE on purpose, so GA4 reports join the two;
    // seconds_to_reach counts from the target being picked.
    const val SEARCH_TARGET_REACHED_EVENT = "search_target_reached_ev"
    const val SEARCH_TARGET_REACHED_SECONDS = "seconds_to_reach"

    // The info card's bookmark adding an object to Saved ("true") or removing it ("false")
    // (search.md, decision 9). Its object_name is OBJECT_LOCKED_NAME, so reports join the two;
    // both are localized, but object_locked_ev's can be the alias a search matched.
    const val BOOKMARK_SET_EVENT = "bookmark_set_ev"
    const val BOOKMARK_SET_ON = "on"

    // Time travel.
    const val TIME_TRAVEL_USED_EVENT = "time_travel_used_ev"
    const val TIME_TRAVEL_EVENT_KEY = "travel_event"

    // Preferences and layers.
    const val PREFERENCE_CHANGE_EVENT = "preference_change_ev"
    const val PREFERENCE_CHANGE_EVENT_VALUE = "value"
    const val LAYER_TOGGLED_EVENT = "layer_toggled_ev"
    const val LAYER_TOGGLED_NAME = "layer_name"
    const val LAYER_TOGGLED_ENABLED = "layer_enabled"
    const val LAYER_PARAMETER_EVENT = "layer_parameter_ev"
    const val LAYER_PARAMETER_LAYER = "layer_name"
    const val LAYER_PARAMETER_KEY = "parameter"
    const val LAYER_PARAMETER_VALUE = "value"

    // Sky legibility. The limit is logged where it is committed (drag end, preset, Check my sky),
    // never per frame, rounded to 0.5 mag. Param names avoid GA4's built-in "source".
    const val FAINTEST_LIMIT_EVENT = "faintest_limit_set_ev"
    const val FAINTEST_LIMIT_MAG = "limit_mag"
    const val FAINTEST_LIMIT_ALL = "all"
    const val FAINTEST_LIMIT_SOURCE = "limit_source"
    const val FAINTEST_LIMIT_SOURCE_SLIDER = "slider"
    const val FAINTEST_LIMIT_SOURCE_PRESET = "preset"
    const val FAINTEST_LIMIT_SOURCE_CHECK_MY_SKY = "check_my_sky"
    const val FAINTEST_LIMIT_PRESET = "limit_preset"

    // "Check my sky" funnel: opened -> completed / cancelled / none_visible. Unavailable fires once
    // per Layers sheet open when the button is disabled, with the reason.
    const val CHECK_MY_SKY_EVENT = "check_my_sky_ev"
    const val CHECK_MY_SKY_STEP = "check_step"
    const val CHECK_MY_SKY_STEP_OPENED = "opened"
    const val CHECK_MY_SKY_STEP_UNAVAILABLE = "unavailable"
    const val CHECK_MY_SKY_STEP_COMPLETED = "completed"
    const val CHECK_MY_SKY_STEP_CANCELLED = "cancelled"
    const val CHECK_MY_SKY_STEP_NONE_VISIBLE = "none_visible"
    const val CHECK_MY_SKY_ASTERISM = "check_asterism"
    const val CHECK_MY_SKY_GROUP = "check_group"
    const val CHECK_MY_SKY_REASON = "check_reason"
    const val CHECK_MY_SKY_REASON_NOT_DARK = "not_dark"
    const val CHECK_MY_SKY_REASON_NOTHING_UP = "nothing_up"
    const val CHECK_MY_SKY_REASON_NO_LOCATION = "no_location"

    // The "About magnitude" popup opened from the Sky section's (i) button. No parameters.
    const val MAGNITUDE_INFO_OPENED_EVENT = "magnitude_info_opened_ev"

    // Object info and the gallery.
    const val OBJECT_INFO_VIEWED_EVENT = "object_info_viewed_ev"
    const val OBJECT_INFO_ID = "object_id"
    const val GALLERY_IMAGE_VIEWED_EVENT = "gallery_image_viewed_ev"
    const val GALLERY_IMAGE_NAME = "image_name"

    // Sensor warnings.

    /**
     * Whether the magnetometer's Z axis agrees with the geomagnetic model: `normal`, `reversed`
     * or `inconclusive`, at most once per process. Uses the `value` parameter, which is already
     * a GA4 custom dimension.
     */
    const val MAGNETOMETER_Z_EVENT = "magnetometer_z_ev"
    const val MAGNETOMETER_Z_VALUE = "value"

    const val NO_SENSORS_WARNING_EVENT = "no_sensors_warning_ev"

    // The low-accuracy compass snackbar (compass-expectations.md C3, C4). Dismissed carries the
    // user's running total of dismissals, across sessions.
    const val COMPASS_SNACKBAR_SHOWN_EVENT = "compass_snackbar_shown_ev"
    const val COMPASS_SNACKBAR_DISMISSED_EVENT = "compass_snackbar_dismissed_ev"
    const val COMPASS_SNACKBAR_DISMISS_COUNT = "dismiss_count"
    const val COMPASS_REMINDERS_STOPPED_EVENT = "compass_reminders_stopped_ev"

    // The warm-welcome funnel.
    const val WARM_WELCOME_STARTED_EVENT = "warm_welcome_started_ev"
    const val WARM_WELCOME_SLIDE_VIEWED_EVENT = "warm_welcome_slide_viewed_ev"
    const val WARM_WELCOME_SLIDE_NUMBER = "slide_number"
    const val WARM_WELCOME_SKIPPED_EVENT = "warm_welcome_skipped_ev"
    const val WARM_WELCOME_COMPLETED_EVENT = "warm_welcome_completed_ev"

    // v2-only: fires once, the first time a device with v1 history launches v2 — no v1
    // equivalent, since v1 never needed to detect a rewrite of itself.
    const val UPGRADED_TO_V2_EVENT = "upgraded_to_v2_ev"
    const val UPGRADED_TO_V2_NEW_VERSION = "new_version"
}

/**
 * v1's session-length buckets (`DynamicStarMapActivity.SessionBucketLength`): the bucket
 * name is the [AnalyticsEvents.SESSION_BUCKET] param of the session-length event.
 */
enum class SessionBucket(private val upperBoundSeconds: Int) {
    LESS_THAN_TEN_SECS(10),
    TEN_SECS_TO_THIRTY_SECS(30),
    THIRTY_SECS_TO_ONE_MIN(60),
    ONE_MIN_TO_FIVE_MINS(300),
    MORE_THAN_FIVE_MINS(Int.MAX_VALUE),
    ;

    companion object {
        fun forSeconds(sessionLengthSeconds: Int): SessionBucket =
            entries.firstOrNull { sessionLengthSeconds < it.upperBoundSeconds } ?: entries.last()
    }
}
