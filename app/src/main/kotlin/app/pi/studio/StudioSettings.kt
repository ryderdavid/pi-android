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

/**
 * Scratch, the daemon's folder for conversations that belong to no project (openspec
 * unify-chat-into-idea-mode D4). It was Chat; the id stays `knowledge` so old sessions and daemons agree.
 */
const val SCRATCH_WORKSPACE = "knowledge"

class StudioProfile(val endpoint: String, val token: String, val workspace: String) {
    fun api(): StudioApi {
        // Debug builds may reach a daemon on the device's own loopback (see StudioApi.debugLoopback).
        val loopback = endpoint.substringAfter("://", "").takeIf { app.pi.BuildConfig.DEBUG && (it.startsWith("127.0.0.1:") || it.startsWith("10.0.2.2:")) }
        return if (loopback != null) StudioApi.debugLoopback("http://$loopback", token) else StudioApi(endpoint, token)
    }
}

/** Flags derived from the pre-Chat `studio.v1` preferences (`remote`, `shell`, `knowledge`). `chat` means Scratch now. */
internal data class StudioFlags(val remote: Boolean, val chat: Boolean, val adoptChat: Boolean)

/**
 * Old installs kept the mode in two booleans beside the profile. Knowledge on → Scratch on the same
 * pairing (the saved workspace is rewritten to [SCRATCH_WORKSPACE] on the next [StudioSettings.load]);
 * a repo or worktree target → that project; anything else stays on this device.
 */
internal fun migrateStudioFlags(paired: Boolean, remote: Boolean, shell: Boolean, knowledge: Boolean): StudioFlags = when {
    paired && shell && knowledge -> StudioFlags(remote = true, chat = true, adoptChat = true)
    paired && remote -> StudioFlags(remote = true, chat = false, adoptChat = false)
    else -> StudioFlags(remote = false, chat = false, adoptChat = false)
}

internal fun isCodeWorkspace(workspace: String) = workspace.startsWith("repo:") || workspace.startsWith("worktree:")

/** Builds 96 to 98 could save the agent's own chat as the place to start. It is no place to work in: Scratch is. */
internal fun startWorkspace(saved: String, research: Boolean = false, project: String? = null): String = when {
    isCodeWorkspace(saved) -> saved
    // Where Research is there, Scratch is its place (openspec add-research-tab D2).
    research && project != null -> project
    else -> SCRATCH_WORKSPACE
}

/**
 * Plain flags only are read on the UI thread; [load] and [selectRemote] decrypt and must run on IO. With [pinned], it is the
 * same pairing always seen from that workspace, and where Coding works does not change (openspec add-research-tab D2).
 */
class StudioSettings(context: Context, private val pinned: String? = null) {
    private val prefs=context.applicationContext.getSharedPreferences("studio.v1",Context.MODE_PRIVATE)

    init {
        if (prefs.getInt("mode.v",1) < 2) {
            val flags = migrateStudioFlags(prefs.contains("profile"), prefs.getBoolean("remote",false),
                prefs.getBoolean("shell",prefs.getBoolean("remote",false)), prefs.getBoolean("knowledge",false))
            prefs.edit().putBoolean("remote",flags.remote)
                .putBoolean("adoptChat",flags.adoptChat).remove("shell").remove("knowledge")
                .putInt("mode.v",2).apply()
        }
    }

    /** A Mac Studio profile is the active target. */
    val remote get() = if (pinned != null) paired else prefs.getBoolean("remote",false)
    /** A pairing is saved, whether or not it is the active target. */
    val paired get() = prefs.contains("profile")
    /** The paired Mac has Research (openspec add-research-tab D4). */
    var macKnowsResearch: Boolean
        get() = prefs.getBoolean("research",false)
        set(value) { prefs.edit().putBoolean("research",value).apply() }
    /** The last project (repo or worktree workspace) used. */
    val lastCodeWorkspace: String? get() = prefs.getString("lastCode",null)
    /** The project the folder picker suggests first when the owner fixed one; null means the last one used. */
    var defaultCodeWorkspace: String?
        get() = prefs.getString("defaultCode",null)
        set(value) { prefs.edit().apply { if (value == null) remove("defaultCode") else putString("defaultCode",value) }.apply() }
    /** The project to suggest: the fixed default, else the last project used. */
    val codeStartWorkspace: String? get() = defaultCodeWorkspace ?: lastCodeWorkspace
    /** Projects, most recently used first. */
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
        if (pinned != null) return
        check(prefs.edit().putBoolean("remote",false).remove("chat").remove("adoptChat").commit())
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
    fun selectRemote(profile:StudioProfile) = choose(profile, use = true)
    /** [use]: work on the Mac from now on. Without it only the saved pairing changes, and who works on the phone goes on there. */
    private fun choose(profile:StudioProfile, use:Boolean) {
        if (pinned != null) return check(profile.workspace == pinned) { "Not the workspace of this session" }
        val edit = prefs.edit().putString("profile",seal(profile)).putBoolean("remote",use || remote)
            .remove("chat").remove("adoptChat")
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
        if (pinned != null) return StudioProfile(saved.endpoint,saved.token,pinned)
        if (isCodeWorkspace(saved.workspace) && lastCodeWorkspace == null)
            prefs.edit().putString("lastCode",saved.workspace).apply()
        if (!prefs.getBoolean("adoptChat",false)) {
            val start = startWorkspace(saved.workspace, macKnowsResearch, codeStartWorkspace)
            if (start == saved.workspace) return saved
            return StudioProfile(saved.endpoint,saved.token,start).also { choose(it, use = false) }
        }
        if (saved.workspace == SCRATCH_WORKSPACE) {
            check(prefs.edit().remove("adoptChat").commit())
            return saved
        }
        val scratch = StudioProfile(saved.endpoint,saved.token,SCRATCH_WORKSPACE)
        selectRemote(scratch)
        return scratch
    }
}
