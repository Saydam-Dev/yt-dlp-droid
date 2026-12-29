package app.ytdroid

import android.Manifest
import android.content.Intent
import android.os.*
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yausername.youtubedl_android.YoutubeDL
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    private var url by mutableStateOf("")

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Store.load(this)
        read(intent)
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 33) perms += Manifest.permission.POST_NOTIFICATIONS
        if (Build.VERSION.SDK_INT < 29) perms += Manifest.permission.WRITE_EXTERNAL_STORAGE
        if (perms.isNotEmpty()) requestPermissions(perms.toTypedArray(), 1)
        setContent {
            MaterialTheme(if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) { Screen() }
            }
        }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); read(intent) }
    private fun read(i: Intent) {
        i.getStringExtra(Intent.EXTRA_TEXT)?.let { t -> url = Regex("https?://\\S+").find(t)?.value ?: t }
    }

    @Composable
    private fun Chips(label: String, items: List<String>, selected: String, pick: (String) -> Unit) {
        Column {
            Text(label)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items.forEach { FilterChip(it == selected, { pick(it) }, { Text(it) }) }
            }
        }
    }

    @Composable
    private fun Screen() {
        var type by remember { mutableStateOf("Video") }
        var height by remember { mutableStateOf("480") }
        var fps by remember { mutableStateOf("30") }
        var codec by remember { mutableStateOf("H.264 MP4") }
        var kbps by remember { mutableStateOf("128") }
        LazyColumn(Modifier.safeDrawingPadding().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), label = { Text("Video link") }, singleLine = true) }
            item { Chips("Type", listOf("Video", "MP3"), type) { type = it } }
            if (type == "Video") {
                item { Chips("Resolution", listOf("144", "240", "360", "480", "720", "1080"), height) { height = it } }
                item { Chips("Preferred FPS", listOf("30", "60"), fps) { fps = it } }
                item { Chips("Format", listOf("H.264 MP4", "Any codec"), codec) { codec = it } }
            }
            item { Chips("Audio kbps", listOf("64", "128", "192", "320"), kbps) { kbps = it } }
            item {
                Button({
                    Store.queue.add(Job(url.trim(), Options(type == "MP3", height, fps, codec.startsWith("H"), kbps)))
                    url = ""
                    val i = Intent(this@MainActivity, DownloadService::class.java)
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
                }, Modifier.fillMaxWidth(), enabled = url.trim().startsWith("http")) { Text("Download") }
            }
            items(Store.queue, key = { it.id }) { job ->
                Column {
                    Text(job.url, maxLines = 1)
                    LinearProgressIndicator({ job.progress }, Modifier.fillMaxWidth())
                    Text(job.status)
                    TextButton({ Store.queue.remove(job); YoutubeDL.getInstance().destroyProcessById(job.id) }) { Text("Remove") }
                }
            }
            item {
                val free = Environment.getExternalStorageDirectory().usableSpace / 1_000_000
                Text("History (${Store.history.sumOf { it.size } / 1_000_000} MB used, $free MB free)", style = MaterialTheme.typography.titleMedium)
            }
            items(Store.history) { item ->
                Row {
                    Text("${item.name} (${item.size / 1_000_000} MB)", Modifier.weight(1f))
                    TextButton({ Store.delete(this@MainActivity, item) }) { Text("Delete") }
                }
            }
            item { TextButton({ update() }) { Text("Update yt-dlp") } }
        }
    }

    private fun update() {
        if (Store.queue.any { !it.status.startsWith("Failed") }) return toast("Wait for downloads to finish")
        toast("Updating yt-dlp")
        thread {
            val msg = runCatching {
                Store.init(this)
                YoutubeDL.getInstance().updateYoutubeDL(applicationContext, YoutubeDL.UpdateChannel.STABLE)
                "yt-dlp is up to date"
            }.getOrElse { "Update failed: ${it.message}" }
            runOnUiThread { toast(msg) }
        }
    }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}
