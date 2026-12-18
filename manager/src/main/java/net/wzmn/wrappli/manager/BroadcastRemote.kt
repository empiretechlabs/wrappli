package net.wzmn.wrappli.manager

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * Polls an ntfy topic and fans the latest message out to every Wrappli-made app on this phone
 * (each posts under its own icon). A Telegram bot (or curl) can publish to the same topic.
 */
object BroadcastRemote {
    private const val JOB_ID = 0xEB01
    private const val TAG = "EmpireBroadcast"

    fun schedule(ctx: Context) {
        val js = ctx.getSystemService(JobScheduler::class.java) ?: return
        val topic = EmpireBroadcast.ntfyTopic(ctx)
        if (topic.isEmpty()) {
            js.cancel(JOB_ID)
            return
        }
        val info = JobInfo.Builder(JOB_ID, ComponentName(ctx, BroadcastRemoteJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(15 * 60 * 1000L)
            .setPersisted(true)
            .build()
        runCatching { js.schedule(info) }
            .onFailure { Log.w(TAG, "schedule: $it") }
    }

    /** One poll now (also used from the Broadcast screen). @return true if a new message was sent. */
    fun pollOnce(ctx: Context): Boolean {
        val topic = EmpireBroadcast.ntfyTopic(ctx)
        if (topic.isEmpty()) return false
        val url = if (topic.startsWith("https://") || topic.startsWith("http://")) topic
        else "https://ntfy.sh/$topic/json?poll=1&since=1h"
        return runCatching {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.setRequestProperty("Accept", "application/x-ndjson, application/json")
            val text = conn.inputStream.use { it.readBytes().toString(StandardCharsets.UTF_8) }
            if (conn.responseCode !in 200..299) return@runCatching false
            val msgs = parse(text)
            val newest = msgs.maxByOrNull { it.time } ?: return@runCatching false
            if (newest.id == EmpireBroadcast.lastRemoteId(ctx)) return@runCatching false
            EmpireBroadcast.setLastRemoteId(ctx, newest.id)
            val title = newest.title.ifEmpty { newest.message.take(40) }
            val body = newest.message.ifEmpty { newest.title }
            EmpireBroadcast.send(ctx, title, body, newest.click)
            true
        }.onFailure { Log.w(TAG, "poll: $it") }.getOrDefault(false)
    }

    private data class Remote(val id: String, val time: Long, val title: String, val message: String, val click: String?)

    private fun parse(text: String): List<Remote> {
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty()) return emptyList()
        // ntfy poll may return NDJSON lines or a JSON array.
        if (lines.size == 1 && lines[0].startsWith("[")) {
            val arr = JSONArray(lines[0])
            return (0 until arr.length()).mapNotNull { i -> row(arr.getJSONObject(i)) }
        }
        return lines.mapNotNull { line ->
            runCatching { row(org.json.JSONObject(line)) }.getOrNull()
        }
    }

    private fun row(o: org.json.JSONObject): Remote? {
        if (o.optString("event") == "open" || o.optString("event") == "keepalive") return null
        val id = o.optString("id").ifEmpty { o.optLong("time").toString() }
        if (id.isEmpty() || id == "0") return null
        return Remote(
            id = id,
            time = o.optLong("time", 0L),
            title = o.optString("title"),
            message = o.optString("message"),
            click = o.optString("click").takeIf { it.startsWith("https://") },
        )
    }
}

class BroadcastRemoteJob : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        Thread {
            try {
                BroadcastRemote.pollOnce(applicationContext)
            } finally {
                jobFinished(params, false)
            }
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters?) = true
}
