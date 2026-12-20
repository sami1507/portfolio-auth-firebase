package com.sami.authapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sami.authapp.ui.theme.AuthProfileTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val client = if (BuildConfig.DEBUG) "" else getString(R.string.default_web_client_id)
        setContent {
            AuthProfileTheme {
                val model = viewModel<ProfileModel>()
                AccountScreen(model, client.isNotBlank()) { model.google(this, client) }
            }
        }
    }
}

@Composable
private fun AccountScreen(model: ProfileModel, googleEnabled: Boolean, google: () -> Unit) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && model.page == Page.PROFILE) model.upload(uri)
    }
    val page = model.page
    val active = !model.busy
    BackHandler(page == Page.RESET || page == Page.REGISTER) { model.show(Page.LOGIN) }
    val title = when (page) {
        Page.LOGIN -> "Sign in"
        Page.REGISTER -> "Create account"
        Page.RESET -> "Reset password"
        Page.VERIFY -> "Verify your email"
        Page.RETRY -> "Check your account"
        Page.PROFILE -> "Your profile"
        Page.SETUP -> "Setup required"
    }
    val wide = Modifier.fillMaxWidth()
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 480.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Spacer(Modifier.height(16.dp))
                Text(if (BuildConfig.DEBUG) "AuthProfile  /  Local test" else "AuthProfile",
                    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                Text(title, style = MaterialTheme.typography.headlineLarge)
                if (!active) LinearProgressIndicator(wide)
                if (page == Page.SETUP) {
                    Text("Firebase configuration is missing. Contact the app maintainer.")
                    return@Column
                }
                if (page in listOf(Page.LOGIN, Page.REGISTER, Page.RESET)) {
                    Field("Email address", model.email, active, KeyboardType.Email) { model.email = it }
                    if (page != Page.RESET) {
                        Field("Password", model.password, active, KeyboardType.Password) { model.password = it }
                    }
                    Button(model::submit, wide, enabled = active) {
                        Text(if (page == Page.RESET) "Request reset link" else title)
                    }
                    if (page == Page.LOGIN) {
                        if (googleEnabled) OutlinedButton(google, wide, enabled = active) {
                            Text("Continue with Google")
                        }
                        OutlinedButton({ model.show(Page.REGISTER) }, wide, enabled = active) {
                            Text("Create account")
                        }
                        TextButton({ model.show(Page.RESET) }, wide, enabled = active) {
                            Text("Forgot password?")
                        }
                    } else TextButton({ model.show(Page.LOGIN) }, wide, enabled = active) {
                        Text("Back to sign in")
                    }
                } else {
                    Text(model.email, style = MaterialTheme.typography.bodyLarge)
                    if (page == Page.PROFILE) {
                        model.photo?.let {
                            Image(it.asImageBitmap(), "Profile photo",
                                Modifier.size(96.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                        }
                        OutlinedButton({ picker.launch("image/*") }, enabled = active) {
                            Text("Choose and upload photo")
                        }
                        Field("Name", model.name, active, KeyboardType.Text) { model.name = it }
                        Field("Phone (optional)", model.phone, active, KeyboardType.Phone) { model.phone = it }
                        Button(model::save, wide, enabled = active) { Text("Save profile") }
                        if (model.error.isNotBlank()) {
                            TextButton(model::reload, wide, enabled = active) { Text("Discard edits and reload") }
                        }
                    } else {
                        Button(model::reload, wide, enabled = active) {
                            Text(if (page == Page.VERIFY) "Check verification" else "Try again")
                        }
                        if (page == Page.VERIFY) {
                            OutlinedButton(model::resend, wide, enabled = active) { Text("Resend verification") }
                        }
                    }
                    TextButton(model::signOut, wide, enabled = active) { Text("Sign out") }
                }
                if (model.error.isNotEmpty() || model.notice.isNotEmpty()) {
                    Text(model.error.ifEmpty { model.notice },
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = if (model.error.isNotEmpty()) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String, active: Boolean, type: KeyboardType, update: (String) -> Unit) {
    OutlinedTextField(
        value, update, Modifier.fillMaxWidth(), enabled = active, label = { Text(label) },
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = type),
        visualTransformation = if (type == KeyboardType.Password) PasswordVisualTransformation()
            else VisualTransformation.None
    )
}
