package com.example.data.remote

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.edit
import com.example.BuildConfig
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"

object AppCheckDiagnostics {
    @Volatile var isInitialized: Boolean = false
        internal set
    @Volatile var providerName: String = "غير مهيأ"
        internal set
    @Volatile var hasDebugSecretFromIntent: Boolean = false
        internal set
    @Volatile var statusNote: String = "لم يبدأ التهيئة"
        internal set
    @Volatile var firestoreDatabaseId: String = ""
        internal set
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        AppCheckDiagnostics.firestoreDatabaseId = runCatching {
            context.getString(R.string.firestore_database_id)
        }.getOrDefault("")

        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)

            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                prefs.edit {
                    putString(DEBUG_SECRET_KEY, debugToken)
                }
                AppCheckDiagnostics.hasDebugSecretFromIntent = true
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                AppCheckDiagnostics.hasDebugSecretFromIntent = false
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            AppCheckDiagnostics.isInitialized = true
            AppCheckDiagnostics.providerName = "DebugAppCheckProviderFactory"
            AppCheckDiagnostics.statusNote = if (AppCheckDiagnostics.hasDebugSecretFromIntent) {
                "مفعّل (Debug مع توكن Intent)"
            } else {
                "مفعّل (Debug تلقائي)"
            }
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            val siteKey = context.getString(R.string.recaptcha_site_key)
            if (siteKey.isNotBlank()) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                AppCheckDiagnostics.isInitialized = true
                AppCheckDiagnostics.providerName = "RecaptchaAppCheckProviderFactory"
                AppCheckDiagnostics.statusNote = "مفعّل (reCAPTCHA Enterprise)"
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            } else {
                AppCheckDiagnostics.isInitialized = false
                AppCheckDiagnostics.providerName = "RecaptchaAppCheckProviderFactory"
                AppCheckDiagnostics.statusNote = "مفتاح recaptcha_site_key فارغ"
                Log.e(TAG, "recaptcha_site_key resource string is blank.")
            }
        }
    } catch (e: Exception) {
        AppCheckDiagnostics.isInitialized = false
        AppCheckDiagnostics.statusNote = "خطأ تهيئة: ${e.localizedMessage ?: "غير معروف"}"
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
