package com.sami.authapp

import android.app.Activity
import android.app.Application
import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.google.firebase.firestore.Source
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

data class Profile(val name: String, val phone: String) {
    val valid get() = name.isNotBlank() && name.length <= 80 &&
        phone.matches(Regex("([+]?[0-9]{7,15})?"))

    fun fields() = mapOf("name" to name, "phone" to phone)
}

class ChangedProfile : Exception()
class GoogleAccountMissing : Exception()

class Accounts private constructor(app: FirebaseApp) {
    companion object {
        // Configure the SDK once per process, before any reads or sign-in.
        private var instance: Accounts? = null

        @Synchronized
        fun open(context: Application): Accounts? {
            instance?.let { return it }
            val app = if (BuildConfig.DEBUG) {
                val options = FirebaseOptions.Builder()
                    .setApplicationId("1:1234567890:android:abcdef1234567890")
                    .setProjectId("demo-authprofile")
                    .setApiKey("demo-local-only")
                    .setStorageBucket("demo-authprofile.appspot.com")
                    .build()
                FirebaseApp.initializeApp(context, options, "local")
            } else FirebaseApp.initializeApp(context) ?: return null
            return Accounts(app).also { instance = it }
        }
    }

    val auth = FirebaseAuth.getInstance(app)
    private val db = FirebaseFirestore.getInstance(app)
    private val storage = FirebaseStorage.getInstance(app)

    init {
        if (BuildConfig.DEBUG) {
            auth.useEmulator("10.0.2.2", 9099)
            db.useEmulator("10.0.2.2", 8080)
            storage.useEmulator("10.0.2.2", 9199)
        }
        db.firestoreSettings = FirebaseFirestoreSettings.Builder(db.firestoreSettings)
            .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build()).build()
        storage.maxDownloadRetryTimeMillis = 10000
        storage.maxUploadRetryTimeMillis = 15000
        storage.maxOperationRetryTimeMillis = 10000
    }

    suspend fun google(activity: Activity, clientId: String) {
        check(!BuildConfig.DEBUG && clientId.isNotBlank())
        val option = GetGoogleIdOption.Builder().setServerClientId(clientId)
            .setFilterByAuthorizedAccounts(false).build()
        val result = try {
            CredentialManager.create(activity).getCredential(
                activity, GetCredentialRequest.Builder().addCredentialOption(option).build()
            ).credential
        } catch (_: NoCredentialException) {
            throw GoogleAccountMissing()
        }
        check(result.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
        val token = GoogleIdTokenCredential.createFrom(result.data).idToken
        auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
    }

    private fun profile(uid: String) = db.collection("profiles").document(uid)
    private fun avatar(uid: String) = storage.reference.child("avatars/$uid/portrait.jpg")

    suspend fun read(uid: String): Profile? {
        val doc = profile(uid).get(Source.SERVER).await()
        return if (!doc.exists()) null
        else Profile(doc.getString("name").orEmpty(), doc.getString("phone").orEmpty())
    }

    suspend fun save(uid: String, previous: Profile?, next: Profile) {
        require(next.valid)
        val ref = profile(uid)
        db.runTransaction { tx ->
            val current = tx.get(ref).data
            if (current != previous?.fields() && current != next.fields()) throw ChangedProfile()
            tx.set(ref, next.fields())
            Unit
        }.await()
    }

    suspend fun photo(uid: String): Bitmap? {
        val bytes = try {
            avatar(uid).getBytes(1024L * 1024).await()
        } catch (ex: StorageException) {
            if (ex.errorCode == StorageException.ERROR_OBJECT_NOT_FOUND) return null
            throw ex
        }
        return withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            require(bounds.outWidth in 1..1024 && bounds.outHeight in 1..1024)
            requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
        }
    }

    suspend fun upload(uid: String, uri: Uri, resolver: ContentResolver): Bitmap {
        val (bitmap, jpeg) = withContext(Dispatchers.IO) {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            require(options.outWidth > 0 && options.outHeight > 0)
            options.inJustDecodeBounds = false
            while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize.coerceAtLeast(1) > 768) {
                options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
            }
            val image = requireNotNull(resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            })
            val bytes = ByteArrayOutputStream().use {
                check(image.compress(Bitmap.CompressFormat.JPEG, 88, it))
                it.toByteArray()
            }
            require(bytes.size <= 1024 * 1024)
            image to bytes
        }
        val meta = StorageMetadata.Builder().setContentType("image/jpeg").build()
        avatar(uid).putBytes(jpeg, meta).await()
        return bitmap
    }
}
