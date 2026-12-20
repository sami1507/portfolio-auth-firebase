package com.sami.authapp

import android.app.Activity
import android.app.Application
import android.net.Uri
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

enum class Page { LOGIN, REGISTER, RESET, VERIFY, RETRY, PROFILE, SETUP }

class ProfileModel(app: Application) : AndroidViewModel(app) {
    private val accounts = Accounts.open(app)
    private val service get() = checkNotNull(accounts)
    private val auth get() = service.auth
    private val user get() = checkNotNull(auth.currentUser)
    private var saved: Profile? = null
    var page by mutableStateOf(Page.LOGIN)
        private set
    var email by mutableStateOf("")
    var password by mutableStateOf("")
    var name by mutableStateOf("")
    var phone by mutableStateOf("")
    var photo by mutableStateOf<Bitmap?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var notice by mutableStateOf("")
        private set
    var error by mutableStateOf("")
        private set

    init {
        if (accounts == null) page = Page.SETUP
        else if (auth.currentUser != null) reload()
    }

    private fun runAction(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = ""
        notice = ""
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: GoogleAccountMissing) {
                error = "Add a Google account on this device or sign in with email."
            } catch (_: androidx.credentials.exceptions.GetCredentialCancellationException) {
                notice = "Google sign-in cancelled."
            } catch (_: ChangedProfile) {
                error = "This profile changed elsewhere. Copy your edits, then reload."
            } catch (_: FirebaseNetworkException) {
                error = "Check your connection and try again."
            } catch (_: FirebaseTooManyRequestsException) {
                error = "Too many attempts. Try again later."
            } catch (_: FirebaseAuthException) {
                error = "Account request failed. Check your email and password or try again."
            } catch (_: IllegalArgumentException) {
                error = "Check the selected file or entered details."
            } catch (_: Exception) {
                error = "Request did not finish. Check your connection and try again."
            } finally {
                busy = false
            }
        }
    }

    fun show(destination: Page) {
        if (busy) return
        password = ""
        error = ""
        notice = ""
        page = destination
    }

    fun submit() = runAction {
        email = email.trim()
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            error = "Enter a valid email address."
            return@runAction
        }
        if (page == Page.RESET) {
            auth.sendPasswordResetEmail(email).await()
            page = Page.LOGIN
            notice = "If the account exists, check your inbox for a reset link."
            return@runAction
        }
        if (password.isEmpty() || (page == Page.REGISTER && password.length < 6)) {
            error = "Enter your password. New passwords need at least 6 characters."
            return@runAction
        }
        if (page == Page.REGISTER) {
            auth.createUserWithEmailAndPassword(email, password).await()
            password = ""
            page = Page.VERIFY
            sendLink()
        } else {
            auth.signInWithEmailAndPassword(email, password).await()
            load()
        }
    }

    fun google(activity: Activity, clientId: String) = runAction {
        service.google(activity, clientId)
        load()
    }

    private suspend fun sendLink() {
        user.sendEmailVerification().await()
        notice = "Verification requested. Open the link, then check again."
    }

    fun resend() = runAction { sendLink() }
    fun reload() = runAction { load() }

    private suspend fun load() {
        password = ""
        val previousPage = page
        if (previousPage != Page.PROFILE) page = Page.RETRY
        email = user.email.orEmpty()
        user.reload().await()
        if (!user.isEmailVerified) {
            page = Page.VERIFY
            if (previousPage == Page.VERIFY) notice = "Email is not verified yet."
            return
        }
        user.getIdToken(true).await()
        saved = service.read(user.uid)
        name = saved?.name ?: user.displayName.orEmpty()
        phone = saved?.phone.orEmpty()
        page = Page.PROFILE
        photo = null
        try {
            photo = service.photo(user.uid)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = "Photo unavailable. Reload to try again."
        }
    }

    fun save() = runAction {
        val next = Profile(name.trim(), phone.trim())
        if (!next.valid) {
            error = "Enter a name (1–80 characters) and an optional phone with 7–15 digits."
            return@runAction
        }
        service.save(user.uid, saved, next)
        saved = next
        name = next.name
        phone = next.phone
        notice = "Profile saved."
    }

    fun upload(uri: Uri) = runAction {
        photo = service.upload(user.uid, uri, getApplication<Application>().contentResolver)
        notice = "Photo updated."
    }

    fun signOut() {
        if (busy) return
        auth.signOut()
        photo = null
        saved = null
        email = ""
        name = ""
        phone = ""
        show(Page.LOGIN)
    }
}
