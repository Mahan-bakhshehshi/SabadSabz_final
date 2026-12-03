package com.samadfood.app

import java.net.InetAddress
import java.net.ServerSocket
import java.security.SecureRandom
import kotlin.concurrent.thread

/**
 * درگاه بانک گاهی با فرم POST باز می‌شود و POST را نمی‌شود به مرورگر گوشی داد.
 * این کلاس یک صفحه‌ی خودکارِ POST را فقط روی 127.0.0.1، با مسیر تصادفی و برای یک بار، در اختیار مرورگر می‌گذارد.
 */
object PayBridge {
    private fun esc(s: String) = s.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;")

    /** آدرس محلی را برمی‌گرداند؛ بعد از یک‌بار باز شدن (یا ۹۰ ثانیه) بسته می‌شود. */
    fun serve(action: String, fields: List<Pair<String, String>>): String {
        val token = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val html = buildString {
            append("<!doctype html><html lang=\"fa\" dir=\"rtl\"><head><meta charset=\"utf-8\"><meta name=\"referrer\" content=\"no-referrer\">")
            append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>انتقال به درگاه</title></head><body style=\"font-family:sans-serif;text-align:center;padding:40px\">")
            append("<form id=\"f\" method=\"post\" action=\"").append(esc(action)).append("\">")
            for ((n, v) in fields) append("<input type=\"hidden\" name=\"").append(esc(n)).append("\" value=\"").append(esc(v)).append("\">")
            append("<p>در حال انتقال به درگاه بانک…</p><noscript><button type=\"submit\">ادامه</button></noscript></form>")
            append("<script>document.getElementById('f').submit()</script></body></html>")
        }.toByteArray(Charsets.UTF_8)
        val server = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        server.soTimeout = 90_000
        thread(isDaemon = true) {
            try {
                var served = false
                while (!served) {
                    val c = server.accept()
                    thread(isDaemon = true) {
                        try {
                            c.soTimeout = 5_000
                            val line = c.getInputStream().bufferedReader().readLine() ?: ""
                            val ok = line.startsWith("GET /$token")
                            val out = c.getOutputStream()
                            if (ok) {
                                out.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nContent-Length: ${html.size}\r\nConnection: close\r\n\r\n").toByteArray())
                                out.write(html)
                            } else out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                            out.flush()
                            if (ok) runCatching { server.close() }
                        } catch (_: Exception) { } finally { runCatching { c.close() } }
                    }
                    if (server.isClosed) served = true
                }
            } catch (_: Exception) { } finally { runCatching { server.close() } }
        }
        return "http://127.0.0.1:${server.localPort}/$token"
    }
}
