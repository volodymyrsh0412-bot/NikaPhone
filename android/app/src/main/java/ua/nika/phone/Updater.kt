package ua.nika.phone

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Updates from GitHub. The builds are published by push-to-github.bat as releases of the open repository NikaPhone-updates:
 * the tag vN and the file NikaPhone-N.apk. If N is bigger than the number of this build, the file is downloaded and installed
 * through the installer of Android (it asks to confirm).
 */
object Updater {
  private const val PREF_LAST = "update_last_check"
  private const val PREF_READY = "update_ready"
  private const val AUTO_EVERY_MS = 6L * 60 * 60 * 1000
  private const val CH = "nika_phone_updates"
  private const val NOTIF = 4200

  @Volatile private var busy = false
  @Volatile private var waitingPerm = false

  private fun current(): Int = BuildConfig.VERSION_CODE

  /** The check when the app opens: not more often than once in 6 hours. */
  fun autoCheck(c: Context, say: (String) -> Unit) {
    if (!NikaPhone.on(c, "auto_update") || BuildConfig.UPDATE_REPO.isEmpty()) return
    val p = NikaPhone.prefs(c)
    val now = System.currentTimeMillis()
    if (now - p.getLong(PREF_LAST, 0L) < AUTO_EVERY_MS) return
    p.edit().putLong(PREF_LAST, now).apply()
    check(c, false, say)
  }

  /** Looks for a newer build; manual: says also "no updates", and installs. Not manual: downloads and shows a notification. */
  fun check(ctx: Context, manual: Boolean, say: (String) -> Unit) {
    val c = ctx.applicationContext
    val main = Handler(Looper.getMainLooper())
    if (BuildConfig.UPDATE_REPO.isEmpty()) {
      if (manual) say(c.getString(R.string.nika_ph_upd_norepo))
      return
    }
    if (busy) {
      if (manual) say(c.getString(R.string.nika_ph_upd_busy))
      return
    }
    busy = true
    if (manual) say(c.getString(R.string.nika_ph_upd_checking))
    Thread {
        var installing = false
        try {
          val rel = getJson("https://api.github.com/repos/" + BuildConfig.UPDATE_REPO + "/releases/latest")
          val tag = rel.optString("tag_name", "")
          var n = 0
          try {
            n = tag.replace(Regex("[^0-9]"), "").toInt()
          } catch (e: NumberFormatException) {
            // no number in the tag
          }
          var apk: String? = null
          val assets = rel.optJSONArray("assets")
          if (assets != null) {
            for (i in 0 until assets.length()) {
              val a = assets.getJSONObject(i)
              if (a.optString("name", "").lowercase().endsWith(".apk")) {
                apk = a.optString("browser_download_url", "")
                break
              }
            }
          }
          if (n <= current() || apk.isNullOrEmpty()) {
            if (manual) main.post { say(c.getString(R.string.nika_ph_upd_none, current())) }
            return@Thread
          }
          val f = File(c.cacheDir, "update.apk")
          val ready = NikaPhone.prefs(c).getInt(PREF_READY, 0)
          if (ready != n || !f.exists() || f.length() == 0L) {
            if (manual) main.post { say(c.getString(R.string.nika_ph_upd_found, n)) }
            download(apk, f)
            NikaPhone.prefs(c).edit().putInt(PREF_READY, n).apply()
          }
          if (!manual) {
            notifyReady(c, n)
            return@Thread
          }
          main.post { say(c.getString(R.string.nika_ph_upd_install, n)) }
          installing = true
          val target = n
          main.post { install(c, f, say, target) }
          main.postDelayed({ busy = false }, 120000)
        } catch (e: Exception) {
          if (manual) main.post { say(c.getString(R.string.nika_ph_upd_fail, e.message ?: "")) }
        } finally {
          if (!installing) busy = false
        }
      }
      .start()
  }

  /** After the person allowed the installation in the settings of Android: checks again. */
  fun resumeIfAllowed(c: Context, say: (String) -> Unit) {
    if (!waitingPerm) return
    if (Build.VERSION.SDK_INT >= 26 && !c.packageManager.canRequestPackageInstalls()) return
    waitingPerm = false
    check(c, true, say)
  }

  private fun getJson(url: String): JSONObject {
    val conn = URL(url).openConnection() as HttpURLConnection
    try {
      conn.connectTimeout = 15000
      conn.readTimeout = 30000
      conn.setRequestProperty("Accept", "application/vnd.github+json")
      val code = conn.responseCode
      if (code < 200 || code > 299) throw IllegalStateException("GitHub " + code)
      val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
      return JSONObject(text)
    } finally {
      conn.disconnect()
    }
  }

  private fun download(url: String, to: File) {
    var u = url
    for (hop in 0 until 5) {
      val conn = URL(u).openConnection() as HttpURLConnection
      conn.instanceFollowRedirects = false
      conn.connectTimeout = 15000
      conn.readTimeout = 60000
      val code = conn.responseCode
      if (code >= 300 && code < 400) {
        val loc = conn.getHeaderField("Location")
        conn.disconnect()
        if (loc == null) throw IllegalStateException("redirect without address")
        u = loc
        continue
      }
      if (code < 200 || code > 299) throw IllegalStateException("download " + code)
      try {
        conn.inputStream.use { input -> FileOutputStream(to).use { out -> input.copyTo(out) } }
      } finally {
        conn.disconnect()
      }
      return
    }
    throw IllegalStateException("too many redirects")
  }

  private fun install(c: Context, apk: File, say: (String) -> Unit, target: Int) {
    if (Build.VERSION.SDK_INT >= 26 && !c.packageManager.canRequestPackageInstalls()) {
      waitingPerm = true
      busy = false
      say(c.getString(R.string.nika_ph_upd_allow))
      try {
        val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + c.packageName))
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
      } catch (e: Exception) {
        // the person opens the settings by hand
      }
      return
    }
    try {
      val pi = c.packageManager.packageInstaller
      val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
      params.setAppPackageName(c.packageName)
      if (Build.VERSION.SDK_INT >= 31) {
        params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
      }
      val id = pi.createSession(params)
      val s = pi.openSession(id)
      try {
        FileInputStream(apk).use { input ->
          s.openWrite("update.apk", 0, apk.length()).use { out ->
            input.copyTo(out)
            s.fsync(out)
          }
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        val intent = Intent(c, UpdateReceiver::class.java)
        intent.action = UpdateReceiver.ACTION
        intent.putExtra("target", target)
        val pend = PendingIntent.getBroadcast(c, id, intent, flags)
        s.commit(pend.intentSender)
      } finally {
        s.close()
      }
    } catch (e: Exception) {
      busy = false
      say(c.getString(R.string.nika_ph_upd_fail, e.message ?: ""))
    }
  }

  private fun notifyReady(c: Context, n: Int) {
    try {
      val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null) {
        nm.createNotificationChannel(NotificationChannel(CH, c.getString(R.string.nika_ph_upd_chan), NotificationManager.IMPORTANCE_DEFAULT))
      }
      val open = Intent(c, NikaDialerActivity::class.java)
      open.putExtra("install_update", true)
      open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
      val pi = PendingIntent.getActivity(c, NOTIF, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
      val text = c.getString(R.string.nika_ph_upd_ready, n)
      val b = android.app.Notification.Builder(c, CH)
      b.setSmallIcon(R.drawable.ic_stat)
      b.setContentTitle(c.getString(R.string.nika_ph_app))
      b.setContentText(text)
      b.setTicker(text)
      b.setContentIntent(pi)
      b.setAutoCancel(true)
      nm.notify(NOTIF, b.build())
    } catch (e: Exception) {
      // the notification is an extra
    }
  }
}
