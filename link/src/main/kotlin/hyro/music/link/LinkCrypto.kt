package hyro.music.link

import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PublicKey
import java.security.SecureRandom
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * End-to-end encryption for handing a sign-in from the phone to a computer. The computer makes a
 * fresh P-256 key pair for every QR code. The phone makes its own one-off key pair, agrees on a
 * secret with the computer's public key (ECDH), stretches it into an AES key (HKDF-SHA256) and
 * seals the sign-in with AES-256-GCM. Only the computer holding the private key can open it; the
 * relay in between sees only the sealed box. The session ID is bound into both the key and the
 * seal, so a box can't be moved to another session.
 *
 * Everything here is part of Java and Android, so both apps share it unchanged.
 */
object LinkCrypto {
    private val random = SecureRandom()
    private const val Info = "hyro-link-v1"

    /** The curve's parameters, taken once from a generated key: the same on every platform. */
    private val curve: ECParameterSpec by lazy { (newKeyPair().public as ECPublicKey).params }

    fun newKeyPair(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1"), random) }.generateKeyPair()

    /** A fresh session ID: 16 random bytes, 22 characters. Unguessable, so it also guards the relay. */
    fun newSessionId(): String = b64(ByteArray(16).also(random::nextBytes))

    /** The public key as 65 bytes (04 | x | y), how it travels in the QR code. */
    fun publicBytes(key: PublicKey): ByteArray {
        val point = (key as ECPublicKey).w
        return byteArrayOf(4) + fixed(point.affineX) + fixed(point.affineY)
    }

    /** The reverse of [publicBytes]. Throws for anything that isn't a point on the curve. */
    fun publicKey(bytes: ByteArray): PublicKey {
        require(bytes.size == 65 && bytes[0] == 4.toByte()) { "Not a public key" }
        val point = ECPoint(BigInteger(1, bytes.copyOfRange(1, 33)), BigInteger(1, bytes.copyOfRange(33, 65)))
        // The key factory checks that the point lies on the curve.
        return KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(point, curve))
    }

    /** What the phone sends: its one-off public key, the nonce and the sealed sign-in, all base64url. */
    class Sealed(val phoneKey: String, val nonce: String, val box: String)

    /** Seals [plain] for the computer whose public key is [computerKey]. Used by the phone. */
    fun seal(plain: ByteArray, computerKey: ByteArray, session: String): Sealed {
        val mine = newKeyPair()
        val myKey = publicBytes(mine.public)
        val key = derive(agree(mine, publicKey(computerKey)), session, computerKey, myKey)
        val nonce = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            updateAAD(session.encodeToByteArray())
        }
        return Sealed(b64(myKey), b64(nonce), b64(cipher.doFinal(plain)))
    }

    /** Opens what the phone sealed. Throws if it was changed on the way or meant for another key. Used by the computer. */
    fun open(sealed: Sealed, computer: KeyPair, session: String): ByteArray {
        val phoneKey = unb64(sealed.phoneKey)
        val nonce = unb64(sealed.nonce)
        require(nonce.size == 12) { "Bad nonce" }
        val key = derive(agree(computer, publicKey(phoneKey)), session, publicBytes(computer.public), phoneKey)
        return Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            updateAAD(session.encodeToByteArray())
            doFinal(unb64(sealed.box))
        }
    }

    /**
     * Six digits both screens show when a code was typed instead of scanned, taken from the
     * computer's public key. If the relay had swapped the key, the phone would show other digits.
     */
    fun checkCode(computerKey: ByteArray): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(computerKey)
        val number = ((hash[0].toLong() and 0xFF) shl 16 or (hash[1].toLong() and 0xFF shl 8) or (hash[2].toLong() and 0xFF)) % 1_000_000
        return number.toString().padStart(6, '0').let { "${it.take(3)} ${it.drop(3)}" }
    }

    private fun agree(mine: KeyPair, theirs: PublicKey): ByteArray =
        KeyAgreement.getInstance("ECDH").run {
            init(mine.private)
            doPhase(theirs, true)
            generateSecret()
        }

    /** HKDF-SHA256 (RFC 5869) with the session as salt and both public keys in the info. */
    private fun derive(secret: ByteArray, session: String, computerKey: ByteArray, phoneKey: ByteArray): ByteArray {
        val extract = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(session.encodeToByteArray(), "HmacSHA256")) }.doFinal(secret)
        val info = Info.encodeToByteArray() + computerKey + phoneKey + byteArrayOf(1)
        return Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(extract, "HmacSHA256")) }.doFinal(info)
    }

    private fun fixed(n: BigInteger): ByteArray {
        val bytes = n.toByteArray()
        return when {
            bytes.size == 32 -> bytes
            bytes.size > 32 -> bytes.copyOfRange(bytes.size - 32, bytes.size)
            else -> ByteArray(32 - bytes.size) + bytes
        }
    }

    fun b64(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    fun unb64(text: String): ByteArray = Base64.getUrlDecoder().decode(text)
}
