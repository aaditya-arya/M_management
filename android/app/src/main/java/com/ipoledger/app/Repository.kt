package com.ipoledger.app

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
fun JSONObject.rows(key: String): List<JSONObject> = optJSONArray(key)?.objects() ?: emptyList()
fun JSONObject.s(key: String): String = if (isNull(key)) "" else optString(key, "")

/** Encrypted token and recent snapshot storage. Keys remain in Android Keystore. */
class SecureVault(context: Context) {
    private val file = File(context.filesDir, "ledger.vault")
    private val key: SecretKey
        get() {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (store.getKey("ipo-ledger-v1", null) as? SecretKey)?.let { return it }
            return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
                init(KeyGenParameterSpec.Builder("ipo-ledger-v1", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            }.generateKey()
        }
    fun read(): JSONObject = try {
        val parts = file.readText().split(':')
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)))
        JSONObject(String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8))
    } catch (_: Exception) { JSONObject() }
    fun write(value: JSONObject) {
        if ("robolectric".equals(Build.FINGERPRINT, ignoreCase = true)) return
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
        val encrypted = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(cipher.doFinal(value.toString().toByteArray()), Base64.NO_WRAP)
        val temp = File(file.parentFile, "ledger.vault.tmp")
        temp.writeText(encrypted)
        check(temp.renameTo(file)) { "Could not persist the encrypted session" }
    }
    fun clear() { file.delete() }
}

class LedgerModel(application: Application) : AndroidViewModel(application) {
    private val vault = SecureVault(application)
    private var stored = vault.read()
    val hasSavedWorkspace = stored.optString("base_url", "").isNotBlank()
    var baseUrl by mutableStateOf(stored.optString("base_url", "").ifBlank { BuildConfig.DEFAULT_API_BASE_URL })
    private var access = stored.optString("access_token", "")
    private var refreshToken = stored.optString("refresh_token", "")
    var data by mutableStateOf(stored.optJSONObject("snapshot"))
    var authenticated by mutableStateOf(access.isNotBlank())
    var offline by mutableStateOf(data != null)
    var busy by mutableStateOf(false)
    var error by mutableStateOf("")
    var savedMessage by mutableStateOf("")
    var biometricEnabled by mutableStateOf(stored.optBoolean("biometric", false))
    var locked by mutableStateOf(authenticated && biometricEnabled)
    var darkMode by mutableStateOf(stored.optBoolean("dark_mode", false))
    var hideBalances by mutableStateOf(stored.optBoolean("hide_balances", false))
    var updateState by mutableStateOf<UpdateCheckState>(UpdateCheckState.Idle)
    val isAdmin get() = data?.optJSONObject("user")?.s("role") == "admin"
    private fun persist() {
        stored = JSONObject().put("base_url", baseUrl).put("access_token", access).put("refresh_token", refreshToken)
            .put("snapshot", data).put("biometric", biometricEnabled).put("dark_mode", darkMode)
            .put("hide_balances", hideBalances)
        vault.write(stored)
    }
    private fun connection(path: String, method: String): HttpURLConnection {
        val url = URL(baseUrl.trimEnd('/') + "/api/v1" + path)
        require(url.protocol == "https" || (BuildConfig.DEBUG && url.protocol == "http")) { "HTTPS is required for release builds" }
        return (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method; connectTimeout = 90000; readTimeout = 90000
            if (access.isNotBlank()) setRequestProperty("Authorization", "Bearer $access")
            setRequestProperty("Accept", "application/json")
        }
    }
    private fun execute(path: String, body: JSONObject? = null, retry: Boolean = true): JSONObject {
        val conn = connection(path, if (body == null) "GET" else "POST")
        try {
            if (body != null) {
                conn.doOutput = true; conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            if (conn.responseCode == 401 && retry && refreshToken.isNotBlank()) {
                rotateToken()
                return execute(path, body, false)
            }
            val text = (if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: "{}"
            val json = JSONObject(text)
            check(conn.responseCode in 200..299) { json.opt("detail")?.toString() ?: "Request failed (${conn.responseCode})" }
            return json
        } finally { conn.disconnect() }
    }
    private fun rotateToken() {
        val conn = connection("/auth/refresh", "POST")
        try {
            conn.setRequestProperty("X-Refresh-Token", refreshToken)
            if (conn.responseCode != 200) {
                access = ""; refreshToken = ""; data = null; authenticated = false; vault.clear()
                error("Session expired. Sign in again.")
            }
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            access = json.getString("access_token"); refreshToken = json.getString("refresh_token"); persist()
        } finally { conn.disconnect() }
    }
    fun login(email: String, password: String) = viewModelScope.launch {
        busy = true; error = ""
        try {
            val result = withContext(Dispatchers.IO) { execute("/auth/login", JSONObject().put("email", email).put("password", password).put("mobile", true), false) }
            access = result.getString("access_token"); refreshToken = result.getString("refresh_token")
            authenticated = true; locked = false; persist(); synchronize()
        } catch (e: Exception) { error = e.message ?: "Could not sign in" } finally { busy = false }
    }
    suspend fun synchronize() {
        if (!authenticated || locked) return
        try {
            val result = withContext(Dispatchers.IO) { execute("/snapshot") }
            data = result; offline = false; error = ""; persist()
        } catch (e: Exception) { offline = true; error = e.message ?: "Unable to synchronize" }
    }
    fun reload() = viewModelScope.launch { busy = true; synchronize(); busy = false }
    suspend fun observeChanges() {
        withContext(Dispatchers.IO) {
            while (authenticated && !locked) {
                val conn = connection("/events", "GET")
                try {
                    conn.readTimeout = 65000
                    check(conn.responseCode == 200) { "Live sync disconnected" }
                    conn.inputStream.bufferedReader().use { reader ->
                        while (authenticated && !locked) {
                            val line = reader.readLine() ?: break
                            if (line.startsWith("data:")) withContext(Dispatchers.Main) { synchronize() }
                        }
                    }
                } catch (_: Exception) {
                    withContext(Dispatchers.Main) { synchronize() }
                    kotlinx.coroutines.delay(5000)
                } finally { conn.disconnect() }
            }
        }
    }
    fun toggleTheme() { darkMode = !darkMode; persist() }
    fun toggleHideBalances() { hideBalances = !hideBalances; persist() }
    fun enableBiometrics(enabled: Boolean) { biometricEnabled = enabled; persist() }

    fun checkForUpdates() = viewModelScope.launch {
        val rawBase = baseUrl.trim().trimEnd('/')
        if (rawBase.isBlank()) {
            updateState = UpdateCheckState.Failed("Configure your workspace website URL to check for updates.")
            return@launch
        }
        updateState = UpdateCheckState.Checking
        updateState = try {
            val release = withContext(Dispatchers.IO) {
                val url = URL("$rawBase/android-release.json")
                require(url.protocol == "https" || (BuildConfig.DEBUG && url.protocol == "http")) {
                    "HTTPS is required for release builds"
                }
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 30000
                    readTimeout = 30000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Cache-Control", "no-cache")
                }
                try {
                    check(conn.responseCode in 200..299) { "Update feed returned HTTP ${conn.responseCode}" }
                    val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val downloadUrl = json.optString("url", "")
                    require(downloadUrl.startsWith("https://github.com/aaditya-arya/M_management/releases/download/")) {
                        "The release download link could not be verified."
                    }
                    AppReleaseInfo(
                        version = json.getString("version"),
                        url = downloadUrl,
                        sha256 = json.optString("sha256", ""),
                        sizeBytes = json.optLong("sizeBytes", 0L),
                        minimumAndroid = json.optString("minimumAndroid", "9")
                    )
                } finally {
                    conn.disconnect()
                }
            }
            if (isNewerVersion(BuildConfig.VERSION_NAME, release.version)) {
                UpdateCheckState.UpdateAvailable(BuildConfig.VERSION_NAME, release)
            } else {
                UpdateCheckState.UpToDate(BuildConfig.VERSION_NAME)
            }
        } catch (e: Exception) {
            UpdateCheckState.Failed(e.message ?: "Could not check for updates right now.")
        }
    }
    fun logout() = viewModelScope.launch {
        try { withContext(Dispatchers.IO) { execute("/auth/logout", JSONObject()) } } catch (_: Exception) { }
        access = ""; refreshToken = ""; data = null; authenticated = false; locked = false; biometricEnabled = false; vault.clear()
    }
    fun submit(path: String, body: JSONObject, done: () -> Unit) = viewModelScope.launch {
        busy = true; error = ""
        try {
            withContext(Dispatchers.IO) { execute(path, body) }
            synchronize()
            savedMessage = if (offline) "Saved. Reconnect to refresh your balances." else "Record saved. Your ledger is up to date."
            done()
        } catch (e: Exception) { error = e.message ?: "Could not save" } finally { busy = false }
    }
    fun downloadReport(path: String, destination: Uri, done: () -> Unit) = viewModelScope.launch {
        busy = true; error = ""
        try {
            withContext(Dispatchers.IO) {
                var conn = connection(path, "GET")
                try {
                    if (conn.responseCode == 401) { conn.disconnect(); rotateToken(); conn = connection(path, "GET") }
                    check(conn.responseCode in 200..299) { conn.errorStream?.bufferedReader()?.readText() ?: "Report download failed" }
                    getApplication<Application>().contentResolver.openOutputStream(destination)?.use { output -> conn.inputStream.use { it.copyTo(output) } }
                        ?: error("Could not open the selected destination")
                } finally { conn.disconnect() }
            }
            done()
        } catch (e: Exception) { error = e.message ?: "Report download failed" } finally { busy = false }
    }
    fun upload(appId: String, name: String, mime: String, bytes: ByteArray) = viewModelScope.launch {
        busy = true; error = ""
        try {
            require(bytes.size <= 10 * 1024 * 1024) { "Evidence must be 10 MB or smaller" }
            withContext(Dispatchers.IO) {
                val conn = connection("/applications/$appId/attachments", "POST")
                try {
                    val boundary = "ledger-${UUID.randomUUID()}"
                    conn.doOutput = true; conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                    conn.outputStream.use { stream ->
                        val safeName = name.replace(Regex("[\\r\\n\\\"]"), "_")
                        stream.write("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"$safeName\"\r\nContent-Type: $mime\r\n\r\n".toByteArray())
                        stream.write(bytes); stream.write("\r\n--$boundary--\r\n".toByteArray())
                    }
                    check(conn.responseCode in 200..299) { conn.errorStream?.bufferedReader()?.readText() ?: "Upload failed" }
                } finally { conn.disconnect() }
            }
            synchronize()
        } catch (e: Exception) { error = e.message ?: "Attachment failed" } finally { busy = false }
    }
}
