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

class StudioProfile(val endpoint: String, val token: String, val workspace: String) {
    fun api() = StudioApi(endpoint,token)
}

/** Only the active-target flag is read on the UI thread. */
class StudioSettings(context: Context) {
    private val prefs=context.applicationContext.getSharedPreferences("studio.v1",Context.MODE_PRIVATE)
    val remote get() = prefs.getBoolean("remote",false)
    private fun sessionKey(profile: StudioProfile): String {
        val key = (profile.endpoint + "\u0000" + profile.workspace).toByteArray()
        return "session." + Base64.getEncoder().encodeToString(
            java.security.MessageDigest.getInstance("SHA-256").digest(key))
    }
    fun sessionId(profile: StudioProfile) = prefs.getString(sessionKey(profile), null)
    fun rememberSession(profile: StudioProfile, id: String) {
        check(prefs.edit().putString(sessionKey(profile), id).commit())
    }
    fun selectLocal() { check(prefs.edit().putBoolean("remote",false).putBoolean("shell",false).putBoolean("knowledge",false).commit()) }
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
    fun selectRemote(profile:StudioProfile, knowledge:Boolean=false) {
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key())
        val data=JSONObject().put("origin",profile.endpoint).put("secret",profile.token)
            .put("workspace",profile.workspace).toString().toByteArray()
        val blob=Base64.getEncoder().encodeToString(cipher.iv+cipher.doFinal(data))
        check(prefs.edit().putString("profile",blob).putBoolean("remote",profile.workspace!="knowledge")
            .putBoolean("shell",true).putBoolean("knowledge",knowledge).commit())
    }
    fun load():StudioProfile? {
        val bytes=Base64.getDecoder().decode(prefs.getString("profile",null) ?: return null)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,bytes,0,12))
        val data=JSONObject(String(cipher.doFinal(bytes,12,bytes.size-12),Charsets.UTF_8))
        return StudioProfile(data.getString("origin"),data.getString("secret"),data.getString("workspace"))
    }
}
