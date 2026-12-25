package com.billflow.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.FileOutputStream
import java.nio.file.Files as NioFiles
import java.nio.file.StandardCopyOption
import android.util.Base64
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.Strictness
import java.io.File
import java.io.InputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object Files {
    private const val LIMIT = 32 * 1024 * 1024
    private val gson = GsonBuilder().setStrictness(Strictness.STRICT).disableHtmlEscaping().create()
    private val header = "BillFlow-v1\n".toByteArray()

    fun encode(book: Book): ByteArray {
        val root = JsonObject()
        root.addProperty("billflow", 1)
        root.add("book", gson.toJsonTree(book))
        return gson.toJson(root).toByteArray().also {
            require(it.size <= LIMIT) { "File too large. Reduce the number of photos." }
        }
    }

    fun decode(raw: ByteArray): Book {
        require(raw.size <= LIMIT)
        val root = gson.fromJson(raw.toString(Charsets.UTF_8), JsonObject::class.java)
        require(root.get("billflow").asString == "1")
        val data = root.getAsJsonObject("book")
        val book = gson.fromJson(data, Book::class.java).checked()
        require(gson.toJsonTree(book) == data)
        return book
    }

    private fun file(c: Context) = File(c.applicationContext.filesDir, "billflow.json")

    @Synchronized fun read(c: Context): Book {
        val db = file(c)
        return if (!db.exists()) Book() else decode(db.readBytes())
    }

    @Synchronized fun write(c: Context, book: Book) {
        val bytes = encode(book.checked())
        val db = file(c)
        val pending = File(db.parentFile, "billflow.pending")
        // A failed sync or move must propagate to the UI before it acknowledges a payment.
        FileOutputStream(pending).use {
            it.write(bytes)
            it.fd.sync()
        }
        NioFiles.move(pending.toPath(), db.toPath(), StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING)
    }

    // Password-protected exports use a fresh salt and nonce on every write.
    private fun cipher(password: String, salt: ByteArray, nonce: ByteArray, mode: Int): Cipher {
        val spec = PBEKeySpec(password.toCharArray(), salt, 210_000, 256)
        val secret = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec)
        spec.clearPassword()
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(secret.encoded, "AES"), GCMParameterSpec(128, nonce))
            updateAAD(header)
        }
    }

    fun export(book: Book, password: String): ByteArray {
        if (password.isEmpty()) return encode(book)
        val random = SecureRandom()
        val salt = ByteArray(16).also(random::nextBytes)
        val nonce = ByteArray(12).also(random::nextBytes)
        return header + salt + nonce + cipher(password, salt, nonce, Cipher.ENCRYPT_MODE).doFinal(encode(book))
    }

    fun restore(input: InputStream, password: String): Book {
        val raw = java.io.ByteArrayOutputStream().apply {
            val buffer = ByteArray(8192)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                require(size() + n <= LIMIT + 128)
                write(buffer, 0, n)
            }
        }.toByteArray()
        val i = header.size
        if (!raw.copyOfRange(0, i).contentEquals(header)) return decode(raw)
        val c = cipher(password, raw.copyOfRange(i, i + 16), raw.copyOfRange(i + 16, i + 28), Cipher.DECRYPT_MODE)
        return decode(c.doFinal(raw, i + 28, raw.size - i - 28))
    }
}

object Photos {
    fun load(c: Context, uri: Uri): String {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        fun read() = c.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, options) }
        read()
        require(options.outWidth > 0 && options.outHeight > 0)
        options.inJustDecodeBounds = false
        while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize.coerceAtLeast(1) > 640) {
            options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
        }
        val bitmap = requireNotNull(read())
        val side = minOf(bitmap.width, bitmap.height)
        val crop = Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
        val small = Bitmap.createScaledBitmap(crop, 240, 240, true)
        val out = java.io.ByteArrayOutputStream()
        require(small.compress(Bitmap.CompressFormat.JPEG, 85, out))
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    fun bitmap(photo: String): Bitmap? = runCatching {
        val bytes = Base64.decode(photo, Base64.NO_WRAP)
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        require(opts.outWidth == 240 && opts.outHeight == 240)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
}
