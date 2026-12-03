package com.samadfood.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** ذخیره‌ی اختیاری نام کاربری و رمز عبور؛ رمزشده با کلید AndroidKeyStore (کلید از گوشی بیرون نمی‌رود). */
class CredStore(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("sabad_cred", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return g.generateKey()
    }

    private fun enc(s: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val out = c.doFinal(s.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(out, Base64.NO_WRAP)
    }

    private fun dec(s: String): String {
        val (iv, data) = s.split(":").let { it[0] to it[1] }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        return String(c.doFinal(Base64.decode(data, Base64.NO_WRAP)), Charsets.UTF_8)
    }

    /** همه‌ی حساب‌های ذخیره‌شده‌ی این گوشی؛ آخرین حساب استفاده‌شده اول. */
    fun all(): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        runCatching {
            prefs.getString("accts", null)?.let { raw ->
                val arr = org.json.JSONArray(dec(raw))
                for (k in 0 until arr.length()) arr.getJSONObject(k).let { out.add(it.getString("u") to it.getString("p")) }
            }
        }
        if (out.isEmpty()) {          // مهاجرت از نسخه‌های قبل (فقط یک حساب)
            runCatching {
                val u = prefs.getString("u", null); val p = prefs.getString("p", null)
                if (u != null && p != null) out.add(dec(u) to dec(p))
            }
        }
        return out
    }

    private fun write(list: List<Pair<String, String>>) {
        runCatching {
            val arr = org.json.JSONArray()
            list.forEach { arr.put(org.json.JSONObject().put("u", it.first).put("p", it.second)) }
            prefs.edit().remove("u").remove("p").putString("accts", enc(arr.toString())).apply()
        }
    }

    /** حساب را ذخیره می‌کند (اگر بود به‌روز می‌شود) و به ابتدای لیست می‌آورد. */
    fun save(id: String, pw: String) {
        val l = all().filter { it.first != id }.toMutableList()
        l.add(0, id to pw)
        write(l.take(8))
    }

    fun remove(id: String) = write(all().filter { it.first != id })

    /** آخرین حساب استفاده‌شده. */
    fun load(): Pair<String, String>? = all().firstOrNull()

    fun clear() { prefs.edit().clear().apply() }

    private companion object { const val ALIAS = "sabad_cred_key" }
}
