/*
 * Copyright 2026 Nika contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy of
 * the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under
 * the License.
 */
package ua.nika.phone

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast

/**
 * Nika phone: the common state, the settings and small helpers of the dialer, the call screen and the settings of the phone.
 * The phone is a part of the app (it works as the default phone of the system), with its own simple screens.
 */
object NikaPhone {
  const val PREFS = "nika_phone_prefs"
  const val CHANNEL = "nika_phone_call"

  /** True while the system has a call that this app leads. */
  @JvmField @Volatile var callActive = false

  /** True while the screen of the dialer is in front. */
  @JvmField @Volatile var dialerOn = false

  /** True while the cursor is in a field of the dialer (number, search). */
  @JvmField @Volatile var fieldFocused = false

  /** The volume of the call before the button "Sound" made it quiet (-1: nothing saved). */
  @JvmField @Volatile var savedVoiceVolume = -1

  const val G_CALL = 0
  const val G_RECENT = 1
  const val G_CONTACTS = 2
  const val G_DIAL = 3
  const val G_OTHER = 4

  class Sw(@JvmField val key: String, @JvmField val def: Boolean, @JvmField val title: Int, @JvmField val group: Int)

  @JvmField
  val SWITCHES: List<Sw> =
    listOf(
      Sw("show_answer", true, R.string.nika_ph_sw_answer, G_CALL),
      Sw("show_end", true, R.string.nika_ph_sw_end, G_CALL),
      Sw("show_sound", true, R.string.nika_ph_sw_sound, G_CALL),
      Sw("show_hold", false, R.string.nika_ph_sw_hold, G_CALL),
      Sw("show_keypad", false, R.string.nika_ph_sw_keypad, G_CALL),
      Sw("r_journal", true, R.string.nika_ph_sw_journal, G_RECENT),
      Sw("r_multi", true, R.string.nika_ph_sw_multi, G_RECENT),
      Sw("r_delete", true, R.string.nika_ph_sw_delete, G_RECENT),
      Sw("r_copy", true, R.string.nika_ph_sw_copy, G_RECENT),
      Sw("r_add", true, R.string.nika_ph_sw_add, G_RECENT),
      Sw("r_sms", false, R.string.nika_ph_sw_sms, G_RECENT),
      Sw("r_group", true, R.string.nika_ph_sw_group, G_RECENT),
      Sw("r_block", true, R.string.nika_ph_sw_block, G_RECENT),
      Sw("c_copy", true, R.string.nika_ph_sw_copy, G_CONTACTS),
      Sw("c_rename", true, R.string.nika_ph_sw_rename, G_CONTACTS),
      Sw("c_multi", true, R.string.nika_ph_sw_multi, G_CONTACTS),
      Sw("c_delete", true, R.string.nika_ph_sw_delc, G_CONTACTS),
      Sw("c_sms", false, R.string.nika_ph_sw_sms, G_CONTACTS),
      Sw("c_new", true, R.string.nika_ph_sw_newc, G_CONTACTS),
      Sw("c_block", true, R.string.nika_ph_sw_block, G_CONTACTS),
      Sw("d_add", true, R.string.nika_ph_sw_dadd, G_DIAL),
      Sw("d_speed", true, R.string.nika_ph_sw_dspeed, G_DIAL),
      Sw("m_viber", true, R.string.nika_ph_sw_viber, G_OTHER),
      Sw("m_wa", true, R.string.nika_ph_sw_wa, G_OTHER),
      Sw("auto_update", true, R.string.nika_ph_sw_auto, G_OTHER),
    )

  @JvmStatic
  fun prefs(c: Context): SharedPreferences = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  /** Version 9: what the list of contacts shows: 0 the name only, 1 the name and the number, 2 also where it is from. */
  @JvmStatic
  fun contactView(c: Context): Int = prefs(c).getInt("contact_view", 0)

  @JvmStatic
  fun setContactView(c: Context, v: Int) {
    prefs(c).edit().putInt("contact_view", v).apply()
  }

  @JvmStatic
  fun on(c: Context, key: String): Boolean {
    var def = false
    for (s in SWITCHES) {
      if (s.key == key) def = s.def
    }
    return prefs(c).getBoolean("sw_" + key, def)
  }

  @JvmStatic
  fun setOn(c: Context, key: String, value: Boolean) {
    prefs(c).edit().putBoolean("sw_" + key, value).apply()
  }

  @JvmStatic
  fun resetSwitches(c: Context) {
    val e = prefs(c).edit()
    for (s in SWITCHES) e.remove("sw_" + s.key)
    e.apply()
  }

  /** The key press of a digit, star or pound: the screen reader leaves it to the app. */
  @JvmStatic
  fun isDigitKey(code: Int): Boolean =
    (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) ||
      code == KeyEvent.KEYCODE_STAR ||
      code == KeyEvent.KEYCODE_POUND ||
      (code >= KeyEvent.KEYCODE_NUMPAD_0 && code <= KeyEvent.KEYCODE_NUMPAD_9)

  /**
   * True when the gestures of the digit keys must be off: during a call and while the cursor is in a field of the dialer.
   * Then the key goes to the app as an ordinary key.
   */
  @JvmStatic
  fun passKey(event: KeyEvent): Boolean {
    if (!isDigitKey(event.keyCode)) return false
    return callActive || (dialerOn && fieldFocused)
  }

  @JvmStatic
  fun digitChar(code: Int): Char? {
    if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) return ('0' + (code - KeyEvent.KEYCODE_0))
    if (code >= KeyEvent.KEYCODE_NUMPAD_0 && code <= KeyEvent.KEYCODE_NUMPAD_9) return ('0' + (code - KeyEvent.KEYCODE_NUMPAD_0))
    if (code == KeyEvent.KEYCODE_STAR) return '*'
    if (code == KeyEvent.KEYCODE_POUND) return '#'
    return null
  }

  // ---- Viber and WhatsApp: the rows of the contact that the messengers write into the contacts of the phone

  class Messenger(@JvmField val labelRes: Int, @JvmField val intent: Intent)

  /**
   * The ways to call the person through Viber and WhatsApp. The messengers add their own rows to the contact; if the person has
   * such a row, a "call" intent is built from it. Returns an empty list when the person is not in the contacts or has no messengers.
   */
  @JvmStatic
  fun messengers(c: Context, number: String): List<Messenger> {
    val out = ArrayList<Messenger>()
    if (number.isEmpty()) return out
    try {
      val wantViber = on(c, "m_viber")
      val wantWa = on(c, "m_wa")
      if (!wantViber && !wantWa) return out
      var contactId = -1L
      val lookup = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
      val lc = c.contentResolver.query(lookup, arrayOf(ContactsContract.PhoneLookup.CONTACT_ID), null, null, null)
      if (lc != null) {
        try {
          if (lc.moveToFirst()) contactId = lc.getLong(0)
        } finally {
          lc.close()
        }
      }
      if (contactId < 0) return out
      val cur =
        c.contentResolver.query(
          ContactsContract.Data.CONTENT_URI,
          arrayOf(ContactsContract.Data._ID, ContactsContract.Data.MIMETYPE),
          ContactsContract.Data.CONTACT_ID + "=?",
          arrayOf(contactId.toString()),
          null,
        ) ?: return out
      var viber: Intent? = null
      var wa: Intent? = null
      try {
        while (cur.moveToNext()) {
          val id = cur.getLong(0)
          val mime = (cur.getString(1) ?: "").lowercase()
          if (!mime.contains("call")) continue
          if (mime.contains("video")) continue
          val i = Intent(Intent.ACTION_VIEW)
          i.setDataAndType(android.content.ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, id), mime)
          i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          if (mime.contains("viber") && !mime.contains("viber_out") && viber == null) viber = i
          if (mime.contains("whatsapp") && wa == null) wa = i
        }
      } finally {
        cur.close()
      }
      if (wantViber && viber != null) out.add(Messenger(R.string.nika_ph_call_viber, viber))
      if (wantWa && wa != null) out.add(Messenger(R.string.nika_ph_call_wa, wa))
    } catch (e: Throwable) {
      NikaCrash.note(c, "messengers", e)
    }
    return out
  }

  // ---- speed dial

  @JvmStatic
  fun speedNumber(c: Context, digit: Char): String? {
    val s = prefs(c).getString("speed_" + digit, null)
    return if (s.isNullOrEmpty()) null else s
  }

  @JvmStatic
  fun speedName(c: Context, digit: Char): String = prefs(c).getString("speedname_" + digit, "") ?: ""

  @JvmStatic
  fun setSpeed(c: Context, digit: Char, number: String?, name: String?) {
    val e = prefs(c).edit()
    if (number.isNullOrEmpty()) {
      e.remove("speed_" + digit)
      e.remove("speedname_" + digit)
    } else {
      e.putString("speed_" + digit, number)
      e.putString("speedname_" + digit, name ?: "")
    }
    e.apply()
  }

  // ---- SIM cards

  @android.annotation.SuppressLint("MissingPermission")
  @JvmStatic
  fun accounts(c: Context): List<PhoneAccountHandle> {
    try {
      val tm = c.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
      val list = tm.callCapablePhoneAccounts
      if (list != null) return list
    } catch (e: Throwable) {
      // no permission or no telephony
    }
    return ArrayList<PhoneAccountHandle>()
  }

  @JvmStatic
  fun handleKey(h: PhoneAccountHandle): String = h.componentName.flattenToString() + "|" + h.id

  @android.annotation.SuppressLint("MissingPermission")
  @JvmStatic
  fun accountLabel(c: Context, index: Int, h: PhoneAccountHandle): String {
    var label = ""
    try {
      val tm = c.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
      val a = tm.getPhoneAccount(h)
      if (a != null && a.label != null) label = a.label.toString()
    } catch (e: Throwable) {
      // the name stays empty
    }
    return c.getString(R.string.nika_ph_sim_n, index + 1, label)
  }

  /** The SIM card chosen as "always", or null when the app must ask. */
  @JvmStatic
  fun savedAccount(c: Context): PhoneAccountHandle? {
    val saved = prefs(c).getString("sim_always", "") ?: ""
    if (saved.isEmpty()) return null
    for (h in accounts(c)) {
      if (handleKey(h) == saved) return h
    }
    return null
  }

  @JvmStatic
  fun setSavedAccount(c: Context, h: PhoneAccountHandle?) {
    prefs(c).edit().putString("sim_always", if (h == null) "" else handleKey(h)).apply()
  }

  /** Places a call. The handle may be null (the system chooses the SIM card). */
  @android.annotation.SuppressLint("MissingPermission")
  @JvmStatic
  fun placeCall(c: Context, number: String, h: PhoneAccountHandle?): Boolean {
    // Version 6: «call only contacts and the white list»
    if (NikaBlock.outgoingDenied(c, number)) {
      Toast.makeText(c, BT.t(c, "bk_out_denied"), Toast.LENGTH_LONG).show()
      return true
    }
    try {
      val tm = c.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
      val uri = Uri.fromParts("tel", number, null)
      val extras = Bundle()
      if (h != null) extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, h)
      tm.placeCall(uri, extras)
      return true
    } catch (e: Throwable) {
      return false
    }
  }

  // ---- the default phone

  @JvmStatic
  fun isDefault(c: Context): Boolean {
    try {
      val tm = c.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
      return c.packageName == tm.defaultDialerPackage
    } catch (e: Throwable) {
      return false
    }
  }

  @JvmStatic
  fun requestDefault(a: Activity, code: Int) {
    try {
      if (Build.VERSION.SDK_INT >= 29) {
        val rm = a.getSystemService(android.app.role.RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_DIALER)) {
          a.startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_DIALER), code)
          return
        }
      }
      val i = Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
      i.putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, a.packageName)
      a.startActivityForResult(i, code)
    } catch (e: Throwable) {
      Toast.makeText(a, R.string.nika_ph_failed, Toast.LENGTH_LONG).show()
    }
  }

  // ---- names

  @JvmStatic
  fun lookupName(c: Context, number: String): String? {
    if (number.isEmpty()) return null
    try {
      val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
      val cur = c.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)
      if (cur != null) {
        try {
          if (cur.moveToFirst()) return cur.getString(0)
        } finally {
          cur.close()
        }
      }
    } catch (e: Throwable) {
      // no permission: no name
    }
    return null
  }

  // ---- small helpers of the screens

  @JvmStatic
  fun dp(c: Context, v: Int): Int = (v * c.resources.displayMetrics.density + 0.5f).toInt()

  @JvmStatic
  fun makeButton(c: Context, text: String, onClick: Runnable): Button {
    val b = Button(c)
    b.text = text
    b.textSize = 20f
    b.isAllCaps = false
    b.setOnClickListener(View.OnClickListener { onClick.run() })
    return b
  }

  @JvmStatic
  fun makeLabel(c: Context, text: String, size: Float): TextView {
    val t = TextView(c)
    t.text = text
    t.textSize = size
    return t
  }
}
