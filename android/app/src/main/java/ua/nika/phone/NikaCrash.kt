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

import android.app.Application
import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The journal of the crashes: every stop of the app and every caught error is written into a small file. */
object NikaCrash {
  private const val FILE = "nika_phone_crash.txt"
  private const val MAX = 60000

  private fun file(c: Context): File = File(c.filesDir, FILE)

  @JvmStatic
  @Synchronized
  fun write(c: Context, title: String, e: Throwable?) {
    try {
      val sw = StringWriter()
      if (e != null) e.printStackTrace(PrintWriter(sw))
      val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
      val text = "[" + stamp + "] " + title + "\n" + sw.toString() + "\n"
      var old = read(c)
      if (old.length > MAX) old = old.substring(old.length - MAX)
      file(c).writeText(old + text)
    } catch (x: Throwable) {
      // the journal must never stop the app
    }
  }

  /** A caught error that did not stop the app. */
  @JvmStatic
  fun note(c: Context, where: String, e: Throwable) {
    write(c, "error in " + where, e)
  }

  @JvmStatic
  fun read(c: Context): String =
    try {
      val f = file(c)
      if (f.exists()) f.readText() else ""
    } catch (x: Throwable) {
      ""
    }

  @JvmStatic
  fun clear(c: Context) {
    try {
      file(c).delete()
      NikaPhone.prefs(c).edit().remove("crash_seen").apply()
    } catch (x: Throwable) {
      // skip
    }
  }

  /** True when there are crash records that the person has not seen yet. */
  @JvmStatic
  fun hasNew(c: Context): Boolean {
    val len = read(c).length
    return len > 0 && NikaPhone.prefs(c).getInt("crash_seen", 0) != len
  }

  @JvmStatic
  fun markSeen(c: Context) {
    NikaPhone.prefs(c).edit().putInt("crash_seen", read(c).length).apply()
  }

  @JvmStatic
  fun install(app: Application) {
    val old = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { t, e ->
      write(app, "the app stopped, thread " + t.name, e)
      if (old != null) old.uncaughtException(t, e)
    }
  }
}

class NikaApp : Application() {
  override fun onCreate() {
    super.onCreate()
    NikaCrash.install(this)
  }
}
