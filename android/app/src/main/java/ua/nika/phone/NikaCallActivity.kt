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
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.VideoProfile
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Nika phone: the screen of a call. A ringing call: "Answer" and "Decline". During a call: the speaker, the microphone,
 * the sound, hold and "End". The keys of the digits, star and pound send the tones to the other side during the call.
 */
class NikaCallActivity : Activity() {
  private lateinit var nameView: TextView
  private lateinit var stateView: TextView
  private lateinit var answerBtn: Button
  private lateinit var rejectBtn: Button
  private lateinit var speakerBtn: Button
  private lateinit var micBtn: Button
  private lateinit var soundBtn: Button
  private lateinit var holdBtn: Button
  private lateinit var swapBtn: Button
  private lateinit var keypadBtn: Button
  private lateinit var endBtn: Button
  private val handler = Handler(Looper.getMainLooper())
  private var announced = false
  private var closing = false

  private val refresher = Runnable { refresh() }
  private val tick =
    object : Runnable {
      override fun run() {
        refresh()
        handler.postDelayed(this, 1000)
      }
    }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    try {
      if (Build.VERSION.SDK_INT >= 27) {
        setShowWhenLocked(true)
        setTurnScreenOn(true)
      }
      window.addFlags(
        WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
          WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
          WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
      )
    } catch (e: Throwable) {
      // the lock screen is an extra
    }
    val root = LinearLayout(this)
    root.orientation = LinearLayout.VERTICAL
    root.fitsSystemWindows = true
    val pad = NikaPhone.dp(this, 16)
    root.setPadding(pad, pad, pad, pad)
    nameView = NikaPhone.makeLabel(this, "", 30f)
    stateView = NikaPhone.makeLabel(this, "", 22f)
    // The order for the screen reader: the first stop is the speaker, then the microphone, then "End". The name and the state
    // of the call are read aloud when the screen opens and stand at the bottom (the screen reader finds them there too).
    answerBtn = addButton(root, R.string.nika_ph_answer, Runnable { answer() })
    rejectBtn = addButton(root, R.string.nika_ph_reject, Runnable { reject() })
    speakerBtn = addButton(root, R.string.nika_ph_spk_on, Runnable { toggleSpeaker() })
    micBtn = addButton(root, R.string.nika_ph_mic_off, Runnable { toggleMic() })
    endBtn = addButton(root, R.string.nika_ph_hangup, Runnable { hangup() })
    soundBtn = addButton(root, R.string.nika_ph_snd_off, Runnable { toggleSound() })
    holdBtn = addButton(root, R.string.nika_ph_hold, Runnable { toggleHold() })
    swapBtn = addButton(root, R.string.nika_ph_swap, Runnable { swap() })
    keypadBtn = addButton(root, R.string.nika_ph_keypad, Runnable { keypad() })
    root.addView(nameView)
    root.addView(stateView)
    val scroll = ScrollView(this)
    scroll.fitsSystemWindows = true
    scroll.addView(root)
    setContentView(scroll)
    handleAct(intent)
  }

  private fun addButton(root: LinearLayout, text: Int, action: Runnable): Button {
    val b = NikaPhone.makeButton(this, getString(text), action)
    b.minHeight = NikaPhone.dp(this, 64)
    b.textSize = 22f
    root.addView(b)
    return b
  }

  override fun onNewIntent(intent: Intent?) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleAct(intent)
  }

  /** The buttons of the notification of the call come here. */
  private fun handleAct(i: Intent?) {
    if (i == null) return
    val act = i.getStringExtra("act") ?: return
    i.removeExtra("act")
    when (act) {
      "answer" -> answer()
      "reject" -> reject()
      "end" -> hangup()
    }
  }

  override fun onResume() {
    super.onResume()
    NikaInCallService.listener = refresher
    refresh()
    handler.removeCallbacks(tick)
    handler.postDelayed(tick, 1000)
    if (!announced) {
      announced = true
      val p = NikaInCallService.primary()
      if (p != null) {
        val text = NikaInCallService.stateText(this, p) + ", " + NikaInCallService.nameOf(this, p)
        handler.postDelayed({ nameView.announceForAccessibility(text) }, 500)
      }
    }
  }

  override fun onPause() {
    super.onPause()
    if (NikaInCallService.listener === refresher) NikaInCallService.listener = null
    handler.removeCallbacks(tick)
  }

  private fun show(b: Button, visible: Boolean) {
    b.visibility = if (visible) View.VISIBLE else View.GONE
  }

  private fun refresh() {
    val p = NikaInCallService.primary()
    if (p == null) {
      stateView.text = getString(R.string.nika_ph_c_end)
      if (!closing) {
        closing = true
        handler.postDelayed(
          {
            if (NikaInCallService.primary() == null) {
              finish()
            } else {
              closing = false
            }
          },
          900,
        )
      }
      return
    }
    closing = false
    val st = p.state
    val ringing = st == Call.STATE_RINGING
    nameView.text = NikaInCallService.nameOf(this, p)
    var line = NikaInCallService.stateText(this, p)
    try {
      val started = p.details.connectTimeMillis
      if (st == Call.STATE_ACTIVE && started > 0) {
        val secs = ((System.currentTimeMillis() - started) / 1000).toInt()
        if (secs >= 0) line = line + ", " + (secs / 60) + ":" + (if (secs % 60 < 10) "0" else "") + (secs % 60)
      }
    } catch (e: Throwable) {
      // no timer
    }
    stateView.text = line
    val audio: CallAudioState? = NikaInCallService.instance?.callAudioState
    val speaker = audio != null && audio.route == CallAudioState.ROUTE_SPEAKER
    val muted = audio != null && audio.isMuted
    show(answerBtn, ringing && NikaPhone.on(this, "show_answer"))
    show(rejectBtn, ringing && NikaPhone.on(this, "show_answer"))
    show(speakerBtn, !ringing)
    show(micBtn, !ringing)
    show(soundBtn, !ringing && NikaPhone.on(this, "show_sound"))
    show(holdBtn, !ringing && NikaPhone.on(this, "show_hold") && (st == Call.STATE_ACTIVE || st == Call.STATE_HOLDING))
    show(swapBtn, NikaPhone.on(this, "show_hold") && NikaInCallService.calls.size > 1)
    show(keypadBtn, !ringing && NikaPhone.on(this, "show_keypad"))
    show(endBtn, !ringing && NikaPhone.on(this, "show_end"))
    speakerBtn.text = getString(if (speaker) R.string.nika_ph_spk_off else R.string.nika_ph_spk_on)
    micBtn.text = getString(if (muted) R.string.nika_ph_mic_on else R.string.nika_ph_mic_off)
    soundBtn.text = getString(if (NikaPhone.savedVoiceVolume >= 0) R.string.nika_ph_snd_on else R.string.nika_ph_snd_off)
    holdBtn.text = getString(if (st == Call.STATE_HOLDING) R.string.nika_ph_unhold else R.string.nika_ph_hold)
  }

  private fun say(id: Int) {
    nameView.announceForAccessibility(getString(id))
  }

  private fun answer() {
    val p = NikaInCallService.primary() ?: return
    try {
      p.answer(VideoProfile.STATE_AUDIO_ONLY)
    } catch (e: Throwable) {
      Toast.makeText(this, R.string.nika_ph_failed, Toast.LENGTH_SHORT).show()
    }
  }

  private fun reject() {
    val p = NikaInCallService.primary() ?: return
    if (p.state == Call.STATE_RINGING) NikaBlock.onUserReject(this, p)
    try {
      p.reject(false, null)
    } catch (e: Throwable) {
      Toast.makeText(this, R.string.nika_ph_failed, Toast.LENGTH_SHORT).show()
    }
  }

  private fun hangup() {
    val p = NikaInCallService.primary() ?: return
    try {
      if (p.state == Call.STATE_RINGING) {
        NikaBlock.onUserReject(this, p)
        p.reject(false, null)
      } else {
        p.disconnect()
      }
    } catch (e: Throwable) {
      Toast.makeText(this, R.string.nika_ph_failed, Toast.LENGTH_SHORT).show()
    }
  }

  private fun toggleSpeaker() {
    val svc = NikaInCallService.instance ?: return
    val cur: CallAudioState? = svc.callAudioState
    val speaker = cur != null && cur.route == CallAudioState.ROUTE_SPEAKER
    try {
      svc.setAudioRoute(if (speaker) CallAudioState.ROUTE_WIRED_OR_EARPIECE else CallAudioState.ROUTE_SPEAKER)
      say(if (speaker) R.string.nika_ph_a_spk_off else R.string.nika_ph_a_spk_on)
    } catch (e: Throwable) {
      Toast.makeText(this, R.string.nika_ph_failed, Toast.LENGTH_SHORT).show()
    }
  }

  private fun toggleMic() {
    val svc = NikaInCallService.instance ?: return
    val cur: CallAudioState? = svc.callAudioState
    val muted = cur != null && cur.isMuted
    try {
      svc.setMuted(!muted)
      say(if (muted) R.string.nika_ph_a_mic_on else R.string.nika_ph_a_mic_off)
    } catch (e: Throwable) {
      Toast.makeText(this, R.string.nika_ph_failed, Toast.LENGTH_SHORT).show()
    }
  }

  /** "Sound": makes the voice of the other side quiet, and brings it back. */
  private fun toggleSound() {
    try {
      val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
      if (NikaPhone.savedVoiceVolume < 0) {
        NikaPhone.savedVoiceVolume = am.getStreamVolume(AudioManager.STREAM_VOICE_CALL)
        am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, 0, 0)
        say(R.string.nika_ph_a_snd_off)
      } else {
        am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, NikaPhone.savedVoiceVolume, 0)
        NikaPhone.savedVoiceVolume = -1
        say(R.string.nika_ph_a_snd_on)
      }
    } catch (e: Throwable) {
      NikaPhone.savedVoiceVolume = -1
      Toast.makeText(this, R.string.nika_ph_failed, Toast.LENGTH_SHORT).show()
    }
    refresh()
  }

  private fun toggleHold() {
    val p = NikaInCallService.primary() ?: return
    try {
      if (p.state == Call.STATE_HOLDING) p.unhold() else p.hold()
    } catch (e: Throwable) {
      Toast.makeText(this, R.string.nika_ph_failed, Toast.LENGTH_SHORT).show()
    }
  }

  /** With two calls: puts the shown one on hold and brings the other back. */
  private fun swap() {
    val p = NikaInCallService.primary() ?: return
    for (c in NikaInCallService.calls) {
      if (c !== p) {
        try {
          if (c.state == Call.STATE_HOLDING) c.unhold() else p.hold()
        } catch (e: Throwable) {
          Toast.makeText(this, R.string.nika_ph_failed, Toast.LENGTH_SHORT).show()
        }
        return
      }
    }
  }

  /** The keys of the screen: digits, star and pound, for "press 1" of the other side. */
  private fun keypad() {
    val grid = android.widget.GridLayout(this)
    grid.columnCount = 3
    val keys = "123456789*0#"
    for (ch in keys) {
      val b = NikaPhone.makeButton(this, ch.toString(), Runnable { tone(ch) })
      b.minWidth = NikaPhone.dp(this, 88)
      b.minHeight = NikaPhone.dp(this, 64)
      grid.addView(b)
    }
    AlertDialog.Builder(this).setTitle(R.string.nika_ph_keypad).setView(grid).setPositiveButton(R.string.nika_ph_ok, null).show()
  }

  private fun tone(ch: Char) {
    val p = NikaInCallService.primary() ?: return
    try {
      p.playDtmfTone(ch)
      handler.postDelayed(
        {
          try {
            p.stopDtmfTone()
          } catch (e: Throwable) {
            // skip
          }
        },
        160,
      )
    } catch (e: Throwable) {
      // skip
    }
  }

  override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
    val ch = NikaPhone.digitChar(keyCode)
    val p = NikaInCallService.primary()
    if (ch != null && p != null && p.state != Call.STATE_RINGING) {
      if (event == null || event.repeatCount == 0) {
        try {
          p.playDtmfTone(ch)
        } catch (e: Throwable) {
          // skip
        }
      }
      return true
    }
    return super.onKeyDown(keyCode, event)
  }

  override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
    val ch = NikaPhone.digitChar(keyCode)
    val p = NikaInCallService.primary()
    if (ch != null && p != null && p.state != Call.STATE_RINGING) {
      try {
        p.stopDtmfTone()
      } catch (e: Throwable) {
        // skip
      }
      return true
    }
    return super.onKeyUp(keyCode, event)
  }
}
