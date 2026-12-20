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

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService

/**
 * Nika phone: the service of the system for calls. The system tells it about every call, and the call screen
 * (NikaCallActivity) shows and leads them. The ringing and the vibration of an incoming call stay with the system.
 */
class NikaInCallService : InCallService() {
  companion object {
    @JvmField val calls = ArrayList<Call>()
    @JvmField @Volatile var instance: NikaInCallService? = null
    @JvmField @Volatile var listener: Runnable? = null
    private val main = Handler(Looper.getMainLooper())
    const val NOTE_ID = 7109

    /** Tells the call screen that something changed. */
    @JvmStatic
    fun changed() {
      val l = listener
      if (l != null) main.post(l)
    }

    /** The call that the screen shows: a ringing one first, then an active or dialing one, then the first. */
    @JvmStatic
    fun primary(): Call? {
      for (c in calls) {
        if (c.state == Call.STATE_RINGING) return c
      }
      for (c in calls) {
        if (c.state == Call.STATE_ACTIVE || c.state == Call.STATE_DIALING || c.state == Call.STATE_CONNECTING) return c
      }
      return if (calls.isEmpty()) null else calls[0]
    }

    @JvmStatic
    fun numberOf(call: Call): String {
      try {
        val h = call.details.handle
        if (h != null && h.schemeSpecificPart != null) return h.schemeSpecificPart
      } catch (e: Throwable) {
        // no number
      }
      return ""
    }

    /** The name of the contact, or the name that the network gives, or the number. */
    @JvmStatic
    fun nameOf(c: Context, call: Call): String {
      val number = numberOf(call)
      val contact = NikaPhone.lookupName(c, number)
      if (!contact.isNullOrEmpty()) return contact
      try {
        val shown = call.details.callerDisplayName
        if (!shown.isNullOrEmpty()) {
          val extra = NikaBlock.describe(c, number)
          return if (extra.isEmpty()) shown else shown + ", " + extra
        }
      } catch (e: Throwable) {
        // skip
      }
      if (number.isEmpty()) return BT.t(c, "bk_hidden_name")
      // Version 6: the caller ID: own label, operator or country
      val extra = NikaBlock.describe(c, number)
      return if (extra.isEmpty()) number else number + ", " + extra
    }

    @JvmStatic
    fun stateText(c: Context, call: Call): String =
      when (call.state) {
        Call.STATE_RINGING -> c.getString(R.string.nika_ph_c_incoming)
        Call.STATE_DIALING, Call.STATE_CONNECTING -> c.getString(R.string.nika_ph_c_dialing)
        Call.STATE_ACTIVE -> c.getString(R.string.nika_ph_c_active)
        Call.STATE_HOLDING -> c.getString(R.string.nika_ph_c_hold)
        Call.STATE_DISCONNECTED -> c.getString(R.string.nika_ph_c_end)
        else -> c.getString(R.string.nika_ph_c_dialing)
      }
  }

  private val callback =
    object : Call.Callback() {
      override fun onStateChanged(call: Call, state: Int) {
        notifyCall()
        changed()
      }

      override fun onDetailsChanged(call: Call, details: Call.Details) {
        changed()
      }
    }

  override fun onBind(intent: Intent?): android.os.IBinder? {
    instance = this
    return super.onBind(intent)
  }

  override fun onUnbind(intent: Intent?): Boolean {
    calls.clear()
    NikaPhone.callActive = false
    instance = null
    cancelNote()
    changed()
    return super.onUnbind(intent)
  }

  override fun onCallAdded(call: Call) {
    instance = this
    calls.add(call)
    call.registerCallback(callback)
    NikaPhone.callActive = true
    try {
      val i = Intent(this, NikaCallActivity::class.java)
      i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
      startActivity(i)
    } catch (e: Throwable) {
      // the notification below opens the screen
    }
    notifyCall()
    changed()
  }

  override fun onCallRemoved(call: Call) {
    try {
      call.unregisterCallback(callback)
    } catch (e: Throwable) {
      // skip
    }
    calls.remove(call)
    if (calls.isEmpty()) {
      NikaPhone.callActive = false
      cancelNote()
      restoreVoiceVolume()
    } else {
      notifyCall()
    }
    changed()
  }

  override fun onCallAudioStateChanged(audioState: CallAudioState?) {
    changed()
  }

  private fun restoreVoiceVolume() {
    val saved = NikaPhone.savedVoiceVolume
    if (saved < 0) return
    NikaPhone.savedVoiceVolume = -1
    try {
      val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
      am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, saved, 0)
    } catch (e: Throwable) {
      // skip
    }
  }

  private fun cancelNote() {
    try {
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      nm.cancel(NOTE_ID)
    } catch (e: Throwable) {
      // skip
    }
  }

  private fun actionIntent(code: Int, act: String): PendingIntent {
    val i = Intent(this, NikaCallActivity::class.java)
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    if (act.isNotEmpty()) i.putExtra("act", act)
    return PendingIntent.getActivity(this, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
  }

  /** The notification of the call: it opens the call screen, and on a locked phone it shows the screen itself. */
  private fun notifyCall() {
    try {
      val p = primary()
      if (p == null) {
        cancelNote()
        return
      }
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      if (Build.VERSION.SDK_INT >= 26) {
        val ch = NotificationChannel(NikaPhone.CHANNEL, getString(R.string.nika_ph_chan), NotificationManager.IMPORTANCE_HIGH)
        ch.setSound(null, null)
        ch.enableVibration(false)
        nm.createNotificationChannel(ch)
      }
      val ringing = p.state == Call.STATE_RINGING
      val open = actionIntent(1, "")
      val b = Notification.Builder(this, NikaPhone.CHANNEL)
      b.setSmallIcon(android.R.drawable.stat_sys_phone_call)
      b.setContentTitle(nameOf(this, p))
      b.setContentText(stateText(this, p))
      b.setCategory(Notification.CATEGORY_CALL)
      b.setOngoing(true)
      b.setContentIntent(open)
      if (ringing) {
        b.setFullScreenIntent(open, true)
        if (NikaPhone.on(this, "show_answer")) {
          b.addAction(android.R.drawable.sym_action_call, getString(R.string.nika_ph_answer), actionIntent(2, "answer"))
          b.addAction(android.R.drawable.ic_menu_close_clear_cancel, getString(R.string.nika_ph_reject), actionIntent(3, "reject"))
        }
      } else if (NikaPhone.on(this, "show_end")) {
        b.addAction(android.R.drawable.ic_menu_close_clear_cancel, getString(R.string.nika_ph_hangup), actionIntent(4, "end"))
      }
      nm.notify(NOTE_ID, b.build())
    } catch (e: Throwable) {
      // the notification is an extra: the call screen works without it
    }
  }
}
