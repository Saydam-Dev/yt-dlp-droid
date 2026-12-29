package app.ytdroid

import android.app.*
import android.content.*
import android.net.Uri
import android.os.*
import android.provider.MediaStore
import androidx.compose.runtime.*
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

data class Options(val audio: Boolean, val height: String, val fps: String, val h264: Boolean, val kbps: String)

class Job(val url: String, val opt: Options) {
    val id = UUID.randomUUID().toString()
    var status by mutableStateOf("Queued")
    var progress by mutableStateOf(0f)
}

data class Item(val name: String, val uri: String, val size: Long)

object Store {
    val queue = mutableStateListOf<Job>()
    val history = mutableStateListOf<Item>()
    private var ready = false

    @Synchronized fun init(c: Context) {
        if (ready) return
        YoutubeDL.getInstance().init(c.applicationContext)
        FFmpeg.getInstance().init(c.applicationContext)
        ready = true
    }
    private fun prefs(c: Context) = c.getSharedPreferences("app", 0)
    fun load(c: Context) {
        if (history.isNotEmpty()) return
        val a = JSONArray(prefs(c).getString("history", "[]"))
        for (i in 0 until a.length()) a.getJSONObject(i).let {
            history.add(Item(it.getString("n"), it.getString("u"), it.getLong("s")))
        }
    }
    fun save(c: Context) {
        val a = JSONArray()
        history.forEach { a.put(JSONObject().put("n", it.name).put("u", it.uri).put("s", it.size)) }
        prefs(c).edit().putString("history", a.toString()).apply()
    }
    fun delete(c: Context, item: Item) {
        runCatching {
            if (item.uri.startsWith("content:")) c.contentResolver.delete(Uri.parse(item.uri), null, null)
            else File(item.uri).delete()
        }
        history.remove(item); save(c)
    }
}

class DownloadService : Service() {
    private val worker = Executors.newSingleThreadExecutor()
    private val nm get() = getSystemService(NotificationManager::class.java)
    override fun onBind(i: Intent?): IBinder? = null

    private fun note(text: String): Notification {
        val b = if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel("dl", "Downloads", NotificationManager.IMPORTANCE_LOW))
            Notification.Builder(this, "dl")
        } else Notification.Builder(this)
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return b.setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle("yt-dlp droid")
            .setContentText(text).setContentIntent(open).setOnlyAlertOnce(true).build()
    }

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        startForeground(1, note("Preparing"))
        worker.execute {
            while (true) run(Store.queue.firstOrNull { it.status == "Queued" } ?: break)
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private fun run(job: Job) {
        val dir = File(getExternalFilesDir(null) ?: filesDir, job.id)
        try {
            job.status = "Starting"
            Store.init(this)
            val o = job.opt
            val r = YoutubeDLRequest(job.url)
            r.addOption("--no-playlist")
            r.addOption("-o", "${dir.absolutePath}/%(title).80B.%(ext)s")
            if (o.audio) {
                r.addOption("-f", "ba/b")
                r.addOption("-x")
                r.addOption("--audio-format", "mp3")
                r.addOption("--audio-quality", "${o.kbps}K")
            } else {
                r.addOption("-f", "bv*+ba/b")
                var sort = "res:${o.height},fps:${o.fps}"
                if (o.h264) sort += ",vcodec:h264,acodec:aac"
                r.addOption("-S", "$sort,abr:${o.kbps}")
                r.addOption("--merge-output-format", if (o.h264) "mp4" else "mp4/mkv")
            }
            var last = 0L
            YoutubeDL.getInstance().execute(r, job.id) { p, eta, line ->
                val now = SystemClock.elapsedRealtime()
                if (now - last > 700) {
                    last = now
                    job.progress = (p / 100f).coerceIn(0f, 1f)
                    val speed = Regex("at\\s+(\\S+/s)").find(line)?.groupValues?.get(1) ?: ""
                    job.status = "${p.toInt().coerceAtLeast(0)}%  $speed  ${eta.coerceAtLeast(0)}s left"
                    nm.notify(1, note(job.status))
                }
            }
            if (job !in Store.queue) return
            job.status = "Saving"
            val files = dir.listFiles().orEmpty()
            check(files.isNotEmpty()) { "No file was produced" }
            files.forEach { Store.history.add(0, publish(it)) }
            Store.save(this)
            Store.queue.remove(job)
        } catch (e: Exception) {
            job.status = "Failed: " + (e.message ?: "unknown error").takeLast(300)
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun publish(f: File): Item {
        val size = f.length()
        if (Build.VERSION.SDK_INT >= 29) {
            val v = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, f.name)
                put(MediaStore.Downloads.RELATIVE_PATH, "Download/ytdroid")
            }
            val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)!!
            contentResolver.openOutputStream(uri)!!.use { out -> f.inputStream().use { it.copyTo(out) } }
            return Item(f.name, uri.toString(), size)
        }
        val dest = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "ytdroid/${f.name}")
        f.copyTo(dest, overwrite = true)
        return Item(dest.name, dest.path, size)
    }
}
