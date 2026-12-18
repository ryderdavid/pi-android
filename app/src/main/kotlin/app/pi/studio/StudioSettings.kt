package app.pi.studio

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import app.pi.remote.StudioApi
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

/** The daemon's read-only workspace. A session attached to it is Chat; any other workspace is Code. */
const val CHAT_WORKSPACE = "knowledge"

class StudioProfile(val endpoint: String, val token: String, val workspace: String) {
    fun api(): StudioApi {
        // Debug builds may reach a daemon on the device's own loopback (see StudioApi.debugLoopback).
        val loopback = endpoint.substringAfter("://", "").takeIf { app.pi.BuildConfig.DEBUG && (it.startsWith("127.0.0.1:") || it.startsWith("10.0.2.2:")) }
        return if (loopback != null) StudioApi.debugLoopback("http://$loopback", token) else StudioApi(endpoint, token)
    }
}

/** Flags derived from the pre-Chat `studio.v1` preferences (`remote`, `shell`, `knowledge`). */
internal data class StudioFlags(val remote: Boolean, val chat: Boolean, val adoptChat: Boolean)

/**
 * Old installs kept the mode in two booleans beside the profile. Knowledge on → Chat on the same
 * pairing (the saved workspace is rewritten to [CHAT_WORKSPACE] on the next [StudioSettings.load]);
 * a repo or worktree target → Code; anything else stays on this device.
 */
internal fun migrateStudioFlags(paired: Boolean, remote: Boolean, shell: Boolean, knowledge: Boolean): StudioFlags = when {
    paired && shell && knowledge -> StudioFlags(remote = true, chat = true, adoptChat = true)
    paired && remote -> StudioFlags(remote = true, chat = false, adoptChat = false)
    else -> StudioFlags(remote = false, chat = false, adoptChat = false)
}

internal fun isCodeWorkspace(workspace: String) = workspace.startsWith("repo:") || workspace.startsWith("worktree:")

/** Plain flags only are read on the UI thread; [load] and [selectRemote] decrypt and must run on IO. */
class StudioSettings(context: Context) {
    private val prefs=context.applicationContext.getSharedPreferences("studio.v1",Context.MODE_PRIVATE)

    init {
        if (prefs.getInt("mode.v",1) < 2) {
            val flags = migrateStudioFlags(prefs.contains("profile"), prefs.getBoolean("remote",false),
                prefs.getBoolean("shell",prefs.getBoolean("remote",false)), prefs.getBoolean("knowledge",false))
            prefs.edit().putBoolean("remote",flags.remote).putBoolean("chat",flags.chat)
                .putBoolean("adoptChat",flags.adoptChat).remove("shell").remove("knowledge")
                .putInt("mode.v",2).apply()
        }
    }

    /** A Mac Studio profile is the active target (Chat or Code). */
    val remote get() = prefs.getBoolean("remote",false)
    /** The active target is the Chat workspace. */
    val chat get() = remote && prefs.getBoolean("chat",false)
    /** A pairing is saved, whether or not it is the active target. */
    val paired get() = prefs.contains("profile")
    /** The last repo or worktree workspace chosen for Code. */
    val lastCodeWorkspace: String? get() = prefs.getString("lastCode",null)
    /** The project Code opens in when the owner fixed one; null means the last one used. */
    var defaultCodeWorkspace: String?
        get() = prefs.getString("defaultCode",null)
        set(value) { prefs.edit().apply { if (value == null) remove("defaultCode") else putString("defaultCode",value) }.apply() }
    /** Where switching to Code lands: the fixed default, else the last project used. */
    val codeStartWorkspace: String? get() = defaultCodeWorkspace ?: lastCodeWorkspace
    /** Code projects, most recently used first. */
    val recentCodeWorkspaces: List<String>
        get() = prefs.getString("recentCode",null)?.split('\n')?.filter { it.isNotBlank() }
            ?: listOfNotNull(lastCodeWorkspace)

    private fun sessionKey(profile: StudioProfile): String {
        val key = (profile.endpoint + "\u0000" + profile.workspace).toByteArray()
        return "session." + Base64.getEncoder().encodeToString(
            java.security.MessageDigest.getInstance("SHA-256").digest(key))
    }
    fun sessionId(profile: StudioProfile) = prefs.getString(sessionKey(profile), null)
    fun rememberSession(profile: StudioProfile, id: String) {
        check(prefs.edit().putString(sessionKey(profile), id).commit())
    }
    fun selectLocal() {
        check(prefs.edit().putBoolean("remote",false).putBoolean("chat",false).remove("adoptChat").commit())
    }
    private fun key(): SecretKey = synchronized(StudioSettings::class.java) {
        val alias="pi.mac-studio.pairing.v1"
        val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias,null) as? SecretKey) ?: KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore"
        ).run {
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
            generateKey()
        }
    }
    private fun seal(profile: StudioProfile): String {
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key())
        val data=JSONObject().put("origin",profile.endpoint).put("secret",profile.token)
            .put("workspace",profile.workspace).toString().toByteArray()
        return Base64.getEncoder().encodeToString(cipher.iv+cipher.doFinal(data))
    }
    fun selectRemote(profile:StudioProfile) {
        val chat = profile.workspace == CHAT_WORKSPACE
        val edit = prefs.edit().putString("profile",seal(profile)).putBoolean("remote",true)
            .putBoolean("chat",chat).remove("adoptChat")
        if (isCodeWorkspace(profile.workspace)) {
            edit.putString("lastCode",profile.workspace)
            edit.putString("recentCode",(listOf(profile.workspace) + recentCodeWorkspaces).distinct().take(6).joinToString("\n"))
        }
        check(edit.commit())
    }
    fun load():StudioProfile? {
        val bytes=Base64.getDecoder().decode(prefs.getString("profile",null) ?: return null)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,bytes,0,12))
        val data=JSONObject(String(cipher.doFinal(bytes,12,bytes.size-12),Charsets.UTF_8))
        val saved = StudioProfile(data.getString("origin"),data.getString("secret"),data.getString("workspace"))
        if (isCodeWorkspace(saved.workspace) && lastCodeWorkspace == null)
            prefs.edit().putString("lastCode",saved.workspace).apply()
        if (!prefs.getBoolean("adoptChat",false)) return saved
        if (saved.workspace == CHAT_WORKSPACE) {
            check(prefs.edit().remove("adoptChat").commit())
            return saved
        }
        val chat = StudioProfile(saved.endpoint,saved.token,CHAT_WORKSPACE)
        selectRemote(chat)
        return chat
    }
}
