package com.sami.authapp

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

class LocalAccountsTest {
    @Test fun verifiedProfileConflictAndPhoto() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        check(BuildConfig.DEBUG && app.packageName == "com.sami.authapp.local")
        val service = checkNotNull(Accounts.open(app))
        val auth = service.auth
        val email = UUID.randomUUID().toString() + "@example.test"
        val password = UUID.randomUUID().toString()
        try {
            val user = checkNotNull(auth.createUserWithEmailAndPassword(email, password).await().user)
            user.sendEmailVerification().await()
            val server = "http://10.0.2.2:9099"
            val codes = URL("$server/emulator/v1/projects/demo-authprofile/oobCodes")
                .openStream().bufferedReader().use { JSONObject(it.readText()).getJSONArray("oobCodes") }
            val code = (0 until codes.length()).map { codes.getJSONObject(it) }
                .single { it.getString("email") == email }.getString("oobCode")
            val endpoint = "$server/identitytoolkit.googleapis.com/v1/accounts:update?key=demo-local-only"
            val connection = URL(endpoint).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(JSONObject().put("oobCode", code).toString().toByteArray()) }
                assertEquals(200, connection.responseCode)
            } finally {
                connection.disconnect()
            }
            user.reload().await()
            user.getIdToken(true).await()
            assertTrue(user.isEmailVerified)
            val first = Profile("Sample", "001234567")
            val latest = Profile("Updated", "001234567")
            service.save(user.uid, null, first)
            service.save(user.uid, first, latest)
            service.save(user.uid, first, latest) // idempotent retry
            try {
                service.save(user.uid, first, Profile("Stale", ""))
                fail("Stale write must not replace a newer profile")
            } catch (_: ChangedProfile) {
                assertEquals(latest, service.read(user.uid))
            }
            val file = File.createTempFile("sample", ".png", app.cacheDir)
            val bitmap = Bitmap.createBitmap(1600, 800, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.BLUE)
            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            service.upload(user.uid, Uri.fromFile(file), app.contentResolver)
            auth.signOut()
            auth.signInWithEmailAndPassword(email, password).await()
            val image = checkNotNull(service.photo(user.uid))
            assertTrue(image.width in 1..768)
            assertTrue(Color.blue(image.getPixel(0, 0)) > 240)
        } finally {
            auth.signOut()
        }
    }
}
