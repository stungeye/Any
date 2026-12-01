package com.stungeye.llm

import java.io.InputStream
import java.io.OutputStream
import java.security.Key
import java.security.KeyStoreSpi
import java.security.Provider
import java.security.Security
import java.security.cert.Certificate
import java.util.Collections
import java.util.Date
import java.util.Enumeration
import javax.crypto.spec.SecretKeySpec
import org.junit.rules.ExternalResource

/** An Android Keystore for the JVM that holds one AES key, cannot make another, and can fail. */
class FakeAndroidKeystore : ExternalResource() {

    private val provider =
        object : Provider("FakeAndroidKeystore", 1.0, "A fake for tests") {
            init {
                putService(
                    object : Service(this, "KeyStore", "AndroidKeyStore", "fake", null, null) {
                        override fun newInstance(constructorParameter: Any?) = OneKey {
                            beforeGetKey()
                        }
                    }
                )
            }
        }

    /** Runs before each use of the key. */
    var beforeGetKey: () -> Unit = {}

    override fun before() {
        Security.addProvider(provider)
    }

    override fun after() = Security.removeProvider(provider.name)
}

private class OneKey(private val beforeGetKey: () -> Unit) : KeyStoreSpi() {
    override fun engineGetKey(alias: String, password: CharArray?): Key {
        beforeGetKey()
        return SecretKeySpec(ByteArray(32), "AES")
    }

    override fun engineLoad(stream: InputStream?, password: CharArray?) = Unit

    override fun engineContainsAlias(alias: String) = true

    override fun engineIsKeyEntry(alias: String) = true

    override fun engineSize() = 1

    override fun engineAliases(): Enumeration<String> = Collections.emptyEnumeration()

    override fun engineGetCertificateChain(alias: String): Array<Certificate>? = null

    override fun engineGetCertificate(alias: String): Certificate? = null

    override fun engineGetCreationDate(alias: String): Date? = null

    override fun engineGetCertificateAlias(cert: Certificate): String? = null

    override fun engineIsCertificateEntry(alias: String) = false

    override fun engineSetKeyEntry(
        alias: String,
        key: Key,
        password: CharArray?,
        chain: Array<out Certificate>?,
    ) = throw UnsupportedOperationException()

    override fun engineSetKeyEntry(alias: String, key: ByteArray, chain: Array<out Certificate>?) =
        throw UnsupportedOperationException()

    override fun engineSetCertificateEntry(alias: String, cert: Certificate) =
        throw UnsupportedOperationException()

    override fun engineDeleteEntry(alias: String) = throw UnsupportedOperationException()

    override fun engineStore(stream: OutputStream?, password: CharArray?) =
        throw UnsupportedOperationException()
}
